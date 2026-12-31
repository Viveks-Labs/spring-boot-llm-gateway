package com.vlabs.llmgateway.provider;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * One message in a conversation.
 *
 * <p>role says who is speaking:
 * <ul>
 * <li>system: instructions for the model, such as "Answer in one sentence"</li>
 * <li>user: the person asking</li>
 * <li>assistant: an earlier answer from the model</li>
 * </ul>
 */
public record ChatMessage(
        @Schema(allowableValues = {"system", "user", "assistant"}, example = "user")
        @NotNull @Pattern(regexp = "system|user|assistant", message = "must be system, user or assistant") String role,
        @Schema(example = "Explain DNS in one sentence")
        @NotBlank String content) {
}
