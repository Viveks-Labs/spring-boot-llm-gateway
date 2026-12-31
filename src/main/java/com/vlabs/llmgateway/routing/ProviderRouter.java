package com.vlabs.llmgateway.routing;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.vlabs.llmgateway.config.GatewayProperties;
import com.vlabs.llmgateway.provider.AiProvider;
import com.vlabs.llmgateway.provider.AiRequest;
import com.vlabs.llmgateway.provider.AiResponse;
import com.vlabs.llmgateway.provider.ProviderCatalog;
import com.vlabs.llmgateway.provider.ProviderUnavailableException;

/**
 * Decides which provider answers. This is where the switch from one AI service to the next happens.
 *
 * <p>It goes through the providers in the order set by {@code provider-order} and returns the first answer.
 * It moves on to the next one when a provider:
 * <ul>
 * <li>is online and the user set allowCloud to false</li>
 * <li>is paused by its circuit breaker</li>
 * <li>fails, for example because it is stopped or its limit is used up</li>
 * </ul>
 */
@Component
public class ProviderRouter {

    private static final Logger log = LoggerFactory.getLogger(ProviderRouter.class);

    private final List<AiProvider> providers;
    private final CircuitBreakerRegistry breakers;
    private final Duration breakerWait;
    /** The last error of each provider, so that a paused provider can still explain what is wrong. */
    private final Map<String, String> lastErrors = new ConcurrentHashMap<>();

    public ProviderRouter(ProviderCatalog catalog, CircuitBreakerRegistry breakers, GatewayProperties properties) {
        this.providers = catalog.inOrder();
        this.breakers = breakers;
        this.breakerWait = properties.circuitBreaker().retryAfter();
    }

    /**
     * Asks the providers in turn until one answers.
     *
     * @param allowCloud false if the question must stay on this PC
     * @throws NoProviderAvailableException if none can answer
     */
    public RoutedResponse route(AiRequest request, boolean allowCloud) {
        Map<String, String> reasons = new LinkedHashMap<>();
        Duration retryAfter = null;

        for (AiProvider provider : providers) {
            String name = provider.name();
            // The privacy rule. It comes first, so a private question can never reach an online service.
            if (provider.cloud() && !allowCloud) {
                reasons.put(name, "Skipped because allowCloud is false");
                continue;
            }
            try {
                // The circuit breaker makes the call, and counts whether it worked.
                AiResponse response = breakers.circuitBreaker(name).executeSupplier(() -> provider.chat(request));
                return new RoutedResponse(response, provider.cloud(), reasons);
            } catch (ProviderUnavailableException e) {
                // It was asked but could not answer. Remember why, then go on to the next provider.
                log.warn("{} unavailable: {}", name, e.getMessage());
                lastErrors.put(name, e.getMessage());
                reasons.put(name, e.getMessage());
                retryAfter = shortest(retryAfter, e.retryAfter());
            } catch (CallNotPermittedException e) {
                // The circuit breaker is open, so the provider was not called at all.
                reasons.put(name, "Paused after repeated failures. Last error: "
                        + lastErrors.getOrDefault(name, "unknown"));
                retryAfter = shortest(retryAfter, breakerWait);
            }
        }
        throw new NoProviderAvailableException(reasons, retryAfter);
    }

    /** Circuit state per provider: CLOSED means normal, OPEN means paused, HALF_OPEN means testing. */
    public Map<String, CircuitBreaker.State> states() {
        Map<String, CircuitBreaker.State> states = new LinkedHashMap<>();
        providers.forEach(p -> states.put(p.name(), breakers.circuitBreaker(p.name()).getState()));
        return states;
    }

    /** The shorter of two waiting times. Either may be null, which means unknown. */
    private static Duration shortest(Duration a, Duration b) {
        if (a == null || b == null) {
            return a == null ? b : a;
        }
        return a.compareTo(b) <= 0 ? a : b;
    }
}
