package com.vlabs.llmgateway.routing;

import java.time.Duration;
import java.util.Map;

/**
 * Every provider was tried or skipped, and none could answer. The user gets HTTP 503.
 *
 * <p>{@link #reasons()} says why for each one, and {@link #retryAfter()} says when it is worth trying again.
 */
public class NoProviderAvailableException extends RuntimeException {

    private final Map<String, String> reasons;
    private final Duration retryAfter;

    public NoProviderAvailableException(Map<String, String> reasons, Duration retryAfter) {
        super("No AI provider could answer: " + reasons);
        this.reasons = reasons;
        this.retryAfter = retryAfter;
    }

    public Map<String, String> reasons() {
        return reasons;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
