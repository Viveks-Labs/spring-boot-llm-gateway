package com.vlabs.llmgateway.api;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import com.vlabs.llmgateway.provider.ChatMessage;

/**
 * The JSON that POST /v1/chat receives. Only messages is required.
 *
 * <p>The annotations do two jobs: {@code @NotEmpty}, {@code @Positive} and similar ones check the values,
 * and {@code @Schema} adds the explanations that you see in Swagger.
 */
public record ChatRequest(
        @Schema(description = "The conversation so far, oldest first")
        @NotEmpty List<@NotNull @Valid ChatMessage> messages,
        @Schema(description = "0 is focused, 2 is creative. Leave out for the model's default")
        @DecimalMin("0.0") @DecimalMax("2.0") Double temperature,
        @Schema(description = "Longest answer allowed, in tokens")
        @Positive Integer maxTokens,
        @Schema(description = "false keeps the prompt on this PC and never calls Gemini", defaultValue = "true")
        Boolean allowCloud,
        @Schema(description = "true asks the model again instead of using a saved answer", defaultValue = "false")
        Boolean noCache) {
}
