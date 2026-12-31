package com.vlabs.llmgateway.provider;

/**
 * The request itself is the problem, so another provider wouldn't help.
 *
 * <p>The router does not try the next provider. The user gets HTTP 400 with the reason.
 */
public class ProviderRejectedException extends RuntimeException {

    public ProviderRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
