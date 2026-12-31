package com.vlabs.llmgateway.provider;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.vlabs.llmgateway.config.GatewayProperties;

/**
 * Asks any AI service that accepts OpenAI's chat format (POST {base-url}/chat/completions).
 *
 * <p>Many services use this format, including OpenRouter, Groq, Mistral, OpenAI and LM Studio, so this one
 * class can talk to all of them. Only the address, the model and the key differ, and those come from
 * application.yml.
 *
 * <p>One object is created for each service in gateway.openai-compatible that is also in
 * gateway.provider-order, so adding a service needs no new code.
 */
public class OpenAiCompatibleProvider implements AiProvider {

    private static final Duration DEFAULT_WAIT = Duration.ofSeconds(60);

    private final RestClient client;
    private final GatewayProperties.OpenAiCompatible settings;
    private final String apiKey;

    public OpenAiCompatibleProvider(RestClient client, GatewayProperties.OpenAiCompatible settings) {
        this.client = client;
        this.settings = settings;
        this.apiKey = settings.apiKey() == null ? "" : settings.apiKey().strip();
    }

    @Override
    public String name() {
        return settings.name();
    }

    @Override
    public String model() {
        return settings.model();
    }

    @Override
    public boolean cloud() {
        return settings.cloud();
    }

    @Override
    public boolean billed() {
        return settings.billingEnabled();
    }

    @Override
    public AiResponse chat(AiRequest request) {
        // Model servers on this PC usually need no key. Online services always do.
        if (apiKey.isEmpty() && cloud()) {
            throw new ProviderUnavailableException(name() + " API key is not set", null);
        }
        try {
            Reply reply = client.post()
                    .uri("/chat/completions")
                    .headers(this::addKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(toBody(request))
                    .retrieve()
                    .body(Reply.class);
            return toResponse(reply);
        } catch (ResourceAccessException e) {
            throw new ProviderUnavailableException(name() + " could not be reached or timed out", e);
        } catch (RestClientResponseException e) {
            throw translate(e);
        } catch (RestClientException e) {
            throw new ProviderUnavailableException(name() + " sent a reply that could not be read", e);
        }
    }

    /** Sends the key in the Authorization header. Leaves the header out when there is no key. */
    private void addKey(HttpHeaders headers) {
        if (!apiKey.isEmpty()) {
            headers.setBearerAuth(apiKey);
        }
    }

    /** Turns the question into the JSON that OpenAI's format uses. */
    private Map<String, Object> toBody(AiRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", settings.model());
        body.put("stream", false);
        body.put("messages", request.messages().stream()
                .map(m -> Map.of("role", m.role(), "content", m.content()))
                .toList());
        if (request.temperature() != null) {
            body.put("temperature", request.temperature());
        }
        if (request.maxTokens() != null) {
            body.put(settings.maxTokensField(), request.maxTokens());
        }
        return body;
    }

    /** Turns the service's reply into the gateway's own format. */
    private AiResponse toResponse(Reply reply) {
        if (reply == null || reply.choices() == null || reply.choices().isEmpty()) {
            // Some services report a problem inside a normal HTTP 200 reply.
            throw new ProviderUnavailableException(name() + " returned no answer", null);
        }
        Reply.Choice choice = reply.choices().get(0);
        String text = choice.message() == null ? "" : withoutThinking(text(choice.message().content()));
        if (text.isBlank()) {
            throw new ProviderRejectedException(name() + " returned no text (" + choice.finishReason() + ")", null);
        }
        Reply.Usage usage = reply.usage();
        return new AiResponse(text, name(), model(),
                usage == null ? 0 : orZero(usage.promptTokens()), usage == null ? 0 : orZero(usage.completionTokens()));
    }

    /** Most services send the answer as text. A few send a list of parts. */
    private static String text(Object content) {
        if (content instanceof List<?> parts) {
            return parts.stream()
                    .filter(part -> part instanceof Map<?, ?> map && map.get("text") instanceof String)
                    .map(part -> (String) ((Map<?, ?>) part).get("text"))
                    .collect(Collectors.joining());
        }
        return content instanceof String string ? string : "";
    }

    /** Some models put their reasoning in front of the answer, inside a think tag. */
    private static String withoutThinking(String text) {
        String trimmed = text.strip();
        int end = trimmed.indexOf("</think>");
        return trimmed.startsWith("<think>") && end >= 0 ? trimmed.substring(end + "</think>".length()).strip() : text;
    }

    /** Decides what an HTTP error means: try the next provider, or tell the user that the request is wrong. */
    private RuntimeException translate(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        return switch (status) {
            case 400, 422 -> new ProviderRejectedException(name() + " rejected the request: " + shortBody(e), e);
            case 401, 403 -> new ProviderUnavailableException(name() + " refused the API key", e);
            case 402 -> new ProviderUnavailableException(name() + " needs credit or billing on the account", e);
            case 404 -> new ProviderUnavailableException(name() + " could not find the model " + model()
                    + ". Check model and base-url", e);
            case 429 -> new ProviderUnavailableException(name() + " limit reached", retryAfter(e), e);
            default -> new ProviderUnavailableException(name() + " returned HTTP " + status, e);
        };
    }

    /** How long the service asks us to wait, or one minute if it doesn't say. */
    private static Duration retryAfter(RestClientResponseException e) {
        HttpHeaders headers = e.getResponseHeaders();
        String value = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
        return value != null && value.matches("\\d{1,6}") ? Duration.ofSeconds(Long.parseLong(value)) : DEFAULT_WAIT;
    }

    /** The service's own error message, cut short because some send a whole web page. */
    private static String shortBody(RestClientResponseException e) {
        String body = e.getResponseBodyAsString();
        return body.length() <= 500 ? body : body.substring(0, 500) + "...";
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }

    /** The parts of the reply that the gateway needs. Everything else in the JSON is ignored. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Reply(List<Choice> choices, Usage usage) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Choice(Message message, @JsonProperty("finish_reason") String finishReason) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Message(Object content) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Usage(@JsonProperty("prompt_tokens") Integer promptTokens,
                     @JsonProperty("completion_tokens") Integer completionTokens) {
        }
    }
}
