package com.vlabs.llmgateway.config;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Everything under {@code gateway:} in application.yml, as Java objects.
 *
 * <p>Spring fills these in at startup. The names match: {@code provider-order} in the file becomes
 * {@code providerOrder} here, and {@code 500ms} becomes a {@link Duration}.
 *
 * <p>application.yml explains what each setting does.
 */
@ConfigurationProperties("gateway")
public record GatewayProperties(
        List<String> providerOrder,
        boolean allowCloudByDefault,
        Ollama ollama,
        Gemini gemini,
        List<OpenAiCompatible> openaiCompatible,
        Cache cache,
        Breaker circuitBreaker,
        List<Price> pricing) {

    /** The two lists may be left out of the file. Use an empty list then, so no other code has to check for null. */
    public GatewayProperties {
        openaiCompatible = openaiCompatible == null ? List.of() : openaiCompatible;
        pricing = pricing == null ? List.of() : pricing;
    }

    /** The local model server. */
    public record Ollama(String baseUrl, String model, boolean think, String keepAlive,
                         Duration connectTimeout, Duration readTimeout) {
    }

    /** Google's online model. */
    public record Gemini(String baseUrl, String model, String apiKey,
                         Duration connectTimeout, Duration readTimeout, boolean billingEnabled) {

        /** Hides the key, so logging this object can never leak it. */
        @Override
        public String toString() {
            return "Gemini[baseUrl=" + baseUrl + ", model=" + model + ", apiKey=***]";
        }
    }

    /** Any service that accepts OpenAI's chat format. cloud has no default, so nobody can forget it. */
    public record OpenAiCompatible(String name, String baseUrl, String model, String apiKey, Boolean cloud,
                                   boolean billingEnabled,
                                   @DefaultValue("max_tokens") String maxTokensField,
                                   @DefaultValue("5s") Duration connectTimeout,
                                   @DefaultValue("60s") Duration readTimeout) {

        /** Hides the key, so logging this object can never leak it. */
        @Override
        public String toString() {
            return "OpenAiCompatible[name=" + name + ", baseUrl=" + baseUrl + ", model=" + model + ", apiKey=***]";
        }
    }

    /** How long answers are kept, and how many. */
    public record Cache(Duration ttl, long maxEntries) {
    }

    /** When to stop calling a failing provider, and for how long. */
    public record Breaker(int failuresToOpen, Duration retryAfter) {
    }

    /**
     * The price of one model from a given date, in USD per 1 million tokens.
     * A model can have several entries, so a future price change can be added in advance.
     */
    public record Price(String model, LocalDate effectiveFrom,
                        BigDecimal inputPerMillion, BigDecimal outputPerMillion) {
    }
}
