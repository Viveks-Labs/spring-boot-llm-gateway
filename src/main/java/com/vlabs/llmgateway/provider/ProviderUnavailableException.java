package com.vlabs.llmgateway.provider;

import java.time.Duration;

/**
 * The provider can't answer right now, so the router should try the next one.
 *
 * <p>Examples: it is stopped, it took too long, its free limit is used up, or its key is missing.
 */
public class ProviderUnavailableException extends RuntimeException {

    private final Duration retryAfter;

    public ProviderUnavailableException(String message, Throwable cause) {
        this(message, null, cause);
    }

    public ProviderUnavailableException(String message, Duration retryAfter, Throwable cause) {
        super(message, cause);
        this.retryAfter = retryAfter;
    }

    /** How long the provider asked us to wait, or null if it didn't say. */
    public Duration retryAfter() {
        return retryAfter;
    }
}
