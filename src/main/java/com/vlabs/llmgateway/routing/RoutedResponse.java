package com.vlabs.llmgateway.routing;

import java.util.Map;
import java.util.stream.Collectors;

import com.vlabs.llmgateway.provider.AiResponse;

/**
 * An answer, and how the gateway got it.
 *
 * @param response   the answer
 * @param cloud      true if an online service gave it
 * @param passedOver the providers that were tried or skipped first, in order, each with the reason
 */
public record RoutedResponse(AiResponse response, boolean cloud, Map<String, String> passedOver) {

    /** The reasons as one line of text, or null when the first provider answered. */
    public String fallbackReason() {
        return passedOver.isEmpty() ? null : passedOver.entrySet().stream()
                .map(entry -> entry.getKey() + ": " + entry.getValue())
                .collect(Collectors.joining("; "));
    }
}
