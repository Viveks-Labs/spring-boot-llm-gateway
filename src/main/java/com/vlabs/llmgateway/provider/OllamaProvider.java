package com.vlabs.llmgateway.provider;

import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.vlabs.llmgateway.config.GatewayProperties;

/**
 * Asks the model that runs on this PC, through Ollama (POST /api/chat).
 *
 * <p>Free, private and works without internet, but needs Ollama to be running.
 */
@Component
public class OllamaProvider implements AiProvider {

    private final RestClient client;
    private final GatewayProperties.Ollama settings;

    public OllamaProvider(@Qualifier("ollamaClient") RestClient client, GatewayProperties properties) {
        this.client = client;
        this.settings = properties.ollama();
    }

    @Override
    public String name() {
        return "ollama";
    }

    @Override
    public String model() {
        return settings.model();
    }

    @Override
    public boolean cloud() {
        return false;
    }

    @Override
    public boolean billed() {
        return false;
    }

    @Override
    public AiResponse chat(AiRequest request) {
        try {
            OllamaReply reply = client.post()
                    .uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(toBody(request))
                    .retrieve()
                    .body(OllamaReply.class);
            if (reply == null || reply.message() == null || isBlank(reply.message().content())) {
                throw new ProviderUnavailableException("Ollama returned an empty answer", null);
            }
            return new AiResponse(reply.message().content(), name(), settings.model(),
                    orZero(reply.promptEvalCount()), orZero(reply.evalCount()));
        } catch (ResourceAccessException e) {
            throw new ProviderUnavailableException("Ollama is not running or timed out", e);
        } catch (RestClientResponseException e) {
            throw translate(e);
        } catch (RestClientException e) {
            throw new ProviderUnavailableException("Could not read Ollama's reply", e);
        }
    }

    /** Turns the question into the JSON that Ollama expects. */
    private Map<String, Object> toBody(AiRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", settings.model());
        body.put("stream", false);   // send the whole answer at once, not word by word
        body.put("think", settings.think());
        body.put("keep_alive", settings.keepAlive());
        body.put("messages", request.messages().stream()
                .map(m -> Map.of("role", m.role(), "content", m.content()))
                .toList());

        Map<String, Object> options = new LinkedHashMap<>();
        if (request.temperature() != null) {
            options.put("temperature", request.temperature());
        }
        if (request.maxTokens() != null) {
            options.put("num_predict", request.maxTokens());   // Ollama's name for maxTokens
        }
        if (!options.isEmpty()) {
            body.put("options", options);
        }
        return body;
    }

    /** Decides what an HTTP error means: try the next provider, or tell the user that the request is wrong. */
    private RuntimeException translate(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        if (status == 404) {
            return new ProviderUnavailableException("Ollama does not have the model " + settings.model()
                    + ". Download it with: ollama pull " + settings.model(), e);
        }
        if (status == 400) {
            return new ProviderRejectedException("Ollama rejected the request: " + e.getResponseBodyAsString(), e);
        }
        return new ProviderUnavailableException("Ollama returned HTTP " + status, e);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }

    /** The parts of Ollama's reply that the gateway needs. Everything else in the JSON is ignored. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record OllamaReply(Message message,
                       @JsonProperty("prompt_eval_count") Integer promptEvalCount,
                       @JsonProperty("eval_count") Integer evalCount) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Message(String content) {
        }
    }
}
