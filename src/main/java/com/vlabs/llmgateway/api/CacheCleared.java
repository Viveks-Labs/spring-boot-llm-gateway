package com.vlabs.llmgateway.api;

import io.swagger.v3.oas.annotations.media.Schema;

/** The reply of DELETE /v1/cache. */
public record CacheCleared(
        @Schema(description = "How many saved answers were removed", example = "3")
        long clearedAnswers) {
}
