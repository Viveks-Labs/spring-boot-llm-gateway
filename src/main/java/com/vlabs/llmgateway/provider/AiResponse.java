package com.vlabs.llmgateway.provider;

/**
 * The answer in the gateway's own format. Each AI service replies with different JSON, and its provider
 * class turns that into this. So the rest of the code never needs to know which service answered.
 *
 * <p>A token is a small piece of text, about three quarters of an English word. AI services charge by token.
 */
public record AiResponse(String text, String provider, String model, int inputTokens, int outputTokens) {
}
