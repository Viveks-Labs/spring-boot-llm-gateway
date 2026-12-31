package com.vlabs.llmgateway.api;

import java.math.BigDecimal;
import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The JSON that POST /v1/chat returns: the answer, and full details of where it came from and what it cost.
 */
public record ChatReply(
        String answer,
        @Schema(description = "Who answered", example = "ollama")
        String provider,
        String model,
        @Schema(description = "true if this is a saved answer and no provider was called")
        boolean cached,
        @Schema(description = "true if the first provider could not answer")
        boolean fallback,
        String fallbackReason,
        @Schema(description = "Providers passed over before this answer, in order, with the reason")
        Map<String, String> passedOver,
        @Schema(description = "true if the question was sent to an online service this time")
        boolean sentOnline,
        int inputTokens,
        int outputTokens,
        long latencyMs,
        @Schema(description = "What you pay. 0 on the free tier")
        BigDecimal actualCostUsd,
        @Schema(description = "What the same tokens would cost at paid prices. Local models are compared with Gemini")
        BigDecimal paidTierCostUsd) {
}
