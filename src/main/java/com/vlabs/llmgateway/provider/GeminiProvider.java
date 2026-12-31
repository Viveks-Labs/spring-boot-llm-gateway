package com.vlabs.llmgateway.provider;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.vlabs.llmgateway.config.GatewayProperties;

/**
 * Asks Google's Gemini (POST /v1beta/models/{model}:generateContent).
 *
 * <p>Free within daily limits, but needs internet and an API key, and the question leaves this PC.
 */
@Component
public class GeminiProvider implements AiProvider {

    /** Google puts the wait time in the error body, for example "retryDelay": "34s". */
    private static final Pattern RETRY_DELAY = Pattern.compile("\"retryDelay\"\\s*:\\s*\"(\\d+)(?:\\.\\d+)?s\"");

    private final RestClient client;
    private final GatewayProperties.Gemini settings;
    private final String apiKey;

    public GeminiProvider(@Qualifier("geminiClient") RestClient client, GatewayProperties properties) {
        this.client = client;
        this.settings = properties.gemini();
        this.apiKey = settings.apiKey() == null ? "" : settings.apiKey().strip();
    }

    @Override
    public String name() {
        return "gemini";
    }

    @Override
    public String model() {
        return settings.model();
    }

    @Override
    public boolean cloud() {
        return true;
    }

    @Override
    public boolean billed() {
        return settings.billingEnabled();
    }

    @Override
    public AiResponse chat(AiRequest request) {
        if (apiKey.isEmpty()) {
            throw new ProviderUnavailableException("GEMINI_API_KEY is not set", null);
        }
        try {
            // The key goes in a header, never in the address, so it can't end up in a log of addresses.
            GeminiReply reply = client.post()
                    .uri("/v1beta/models/{model}:generateContent", settings.model())
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(toBody(request))
                    .retrieve()
                    .body(GeminiReply.class);
            return toResponse(reply);
        } catch (ResourceAccessException e) {
            throw new ProviderUnavailableException("Gemini could not be reached or timed out", e);
        } catch (RestClientResponseException e) {
            throw translate(e);
        } catch (RestClientException e) {
            throw new ProviderUnavailableException("Could not read Gemini's reply", e);
        }
    }

    /** Turns the question into the JSON that Gemini expects. */
    private Map<String, Object> toBody(AiRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();

        // Gemini takes system messages separately and calls the assistant "model".
        List<Map<String, String>> system = request.messages().stream()
                .filter(m -> m.role().equals("system"))
                .map(m -> Map.of("text", m.content()))
                .toList();
        if (!system.isEmpty()) {
            body.put("systemInstruction", Map.of("parts", system));
        }
        body.put("contents", request.messages().stream()
                .filter(m -> !m.role().equals("system"))
                .map(m -> Map.of(
                        "role", m.role().equals("assistant") ? "model" : "user",
                        "parts", List.of(Map.of("text", m.content()))))
                .toList());

        Map<String, Object> generation = new LinkedHashMap<>();
        if (request.temperature() != null) {
            generation.put("temperature", request.temperature());
        }
        if (request.maxTokens() != null) {
            generation.put("maxOutputTokens", request.maxTokens());
        }
        if (!generation.isEmpty()) {
            body.put("generationConfig", generation);
        }
        return body;
    }

    /** Turns Gemini's reply into the gateway's own format. */
    private AiResponse toResponse(GeminiReply reply) {
        if (reply == null) {
            throw new ProviderUnavailableException("Gemini returned an empty reply", null);
        }
        if (reply.promptFeedback() != null && reply.promptFeedback().blockReason() != null) {
            throw new ProviderRejectedException("Gemini blocked the prompt: "
                    + reply.promptFeedback().blockReason(), null);
        }
        GeminiReply.Candidate candidate = reply.candidates() == null || reply.candidates().isEmpty()
                ? null : reply.candidates().get(0);
        String text = candidate == null || candidate.content() == null || candidate.content().parts() == null
                ? ""
                : candidate.content().parts().stream()
                        .filter(part -> part.text() != null && !Boolean.TRUE.equals(part.thought()))
                        .map(GeminiReply.Part::text)
                        .collect(Collectors.joining());
        if (text.isBlank()) {
            String reason = candidate == null ? "no candidates" : candidate.finishReason();
            throw new ProviderRejectedException("Gemini returned no text (" + reason + ")", null);
        }
        GeminiReply.Usage usage = reply.usageMetadata();
        int input = usage == null ? 0 : orZero(usage.promptTokenCount());
        // Thinking tokens are billed as output.
        int output = usage == null ? 0 : orZero(usage.candidatesTokenCount()) + orZero(usage.thoughtsTokenCount());
        return new AiResponse(text, name(), settings.model(), input, output);
    }

    /** Decides what an HTTP error means: try the next provider, or tell the user that the request is wrong. */
    private RuntimeException translate(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        String body = e.getResponseBodyAsString();
        if (status == 401 || status == 403 || body.contains("API_KEY_INVALID")) {
            return new ProviderUnavailableException("Gemini refused the API key. Check GEMINI_API_KEY", e);
        }
        if (status == 429) {
            return new ProviderUnavailableException("Gemini free-tier limit reached", retryDelay(body), e);
        }
        if (status == 404) {
            return new ProviderUnavailableException("Gemini does not have the model " + settings.model(), e);
        }
        if (status == 400) {
            return new ProviderRejectedException("Gemini rejected the request: " + body, e);
        }
        return new ProviderUnavailableException("Gemini returned HTTP " + status, e);
    }

    /** How long Google asks us to wait, or one minute if it doesn't say. */
    private static Duration retryDelay(String body) {
        Matcher matcher = RETRY_DELAY.matcher(body);
        return matcher.find() ? Duration.ofSeconds(Long.parseLong(matcher.group(1)) + 1) : Duration.ofSeconds(60);
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }

    /** The parts of Gemini's reply that the gateway needs. Everything else in the JSON is ignored. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record GeminiReply(List<Candidate> candidates, PromptFeedback promptFeedback, Usage usageMetadata) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Candidate(Content content, String finishReason) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Content(List<Part> parts) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Part(String text, Boolean thought) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        record PromptFeedback(String blockReason) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Usage(Integer promptTokenCount, Integer candidatesTokenCount, Integer thoughtsTokenCount) {
        }
    }
}
