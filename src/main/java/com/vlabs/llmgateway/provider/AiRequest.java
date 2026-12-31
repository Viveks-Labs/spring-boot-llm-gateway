package com.vlabs.llmgateway.provider;

import java.util.List;

/**
 * The question in the gateway's own format. Every provider receives this and turns it into the JSON that
 * its own AI service expects.
 *
 * @param messages    the conversation so far, oldest first
 * @param temperature how varied the answer may be, or null for the model's default
 * @param maxTokens   the longest answer allowed, or null for the model's default
 */
public record AiRequest(List<ChatMessage> messages, Double temperature, Integer maxTokens) {
}
