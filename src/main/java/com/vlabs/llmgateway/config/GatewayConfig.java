package com.vlabs.llmgateway.config;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig.SlidingWindowType;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.vlabs.llmgateway.provider.ProviderUnavailableException;

/**
 * Creates the shared objects that the other classes need: the HTTP clients, the circuit breakers and the clock.
 *
 * <p>Each method marked {@code @Bean} creates one object. Spring keeps it and passes it to any class that
 * asks for it in its constructor.
 */
@Configuration
public class GatewayConfig {

    /** Calls Ollama. Its timeouts differ from Gemini's, because loading a local model can take a minute. */
    @Bean
    public RestClient ollamaClient(RestClient.Builder builder, GatewayProperties properties) {
        GatewayProperties.Ollama ollama = properties.ollama();
        return httpClient(builder, ollama.baseUrl(), ollama.connectTimeout(), ollama.readTimeout());
    }

    /** Calls Gemini. */
    @Bean
    public RestClient geminiClient(RestClient.Builder builder, GatewayProperties properties) {
        GatewayProperties.Gemini gemini = properties.gemini();
        return httpClient(builder, gemini.baseUrl(), gemini.connectTimeout(), gemini.readTimeout());
    }

    /**
     * Gives each provider its own circuit breaker.
     *
     * <p>A circuit breaker remembers that something is failing, so the gateway does not wait for it again
     * on every request. It has three states:
     * <ul>
     * <li>CLOSED: normal, requests go through</li>
     * <li>OPEN: paused after {@code failures-to-open} failures in a row, requests skip this provider</li>
     * <li>HALF_OPEN: after {@code retry-after}, one request is let through as a test. If it works, the
     * state goes back to CLOSED. If not, it goes back to OPEN</li>
     * </ul>
     *
     * <p>Only {@link ProviderUnavailableException} counts as a failure. A bad request from the user does not.
     */
    @Bean
    public CircuitBreakerRegistry circuitBreakers(GatewayProperties properties) {
        GatewayProperties.Breaker breaker = properties.circuitBreaker();
        return CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .slidingWindowType(SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(breaker.failuresToOpen())
                .minimumNumberOfCalls(breaker.failuresToOpen())
                .failureRateThreshold(100)
                .waitDurationInOpenState(breaker.retryAfter())
                .permittedNumberOfCallsInHalfOpenState(1)
                .recordExceptions(ProviderUnavailableException.class)
                .build());
    }

    /** The time of day. A separate object, so that tests can use a fixed date to check prices. */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }

    /**
     * Builds an HTTP client for one provider.
     *
     * <p>The connect timeout is how long to wait for the server to accept the connection. The read timeout
     * is how long to wait for the answer after that. Without them, a stuck provider would block forever.
     */
    public static RestClient httpClient(RestClient.Builder builder, String baseUrl,
                                        Duration connectTimeout, Duration readTimeout) {
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(connectTimeout)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(readTimeout);
        return builder.clone().baseUrl(baseUrl).requestFactory(factory).build();
    }
}
