package com.vlabs.llmgateway;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.vlabs.llmgateway.api.ChatReply;
import com.vlabs.llmgateway.api.ChatRequest;
import com.vlabs.llmgateway.api.ChatService;
import com.vlabs.llmgateway.cache.ResponseCache;
import com.vlabs.llmgateway.config.GatewayConfig;
import com.vlabs.llmgateway.config.GatewayProperties;
import com.vlabs.llmgateway.provider.ChatMessage;
import com.vlabs.llmgateway.provider.GeminiProvider;
import com.vlabs.llmgateway.provider.OllamaProvider;
import com.vlabs.llmgateway.provider.ProviderCatalog;
import com.vlabs.llmgateway.provider.ProviderRejectedException;
import com.vlabs.llmgateway.routing.NoProviderAvailableException;
import com.vlabs.llmgateway.routing.ProviderRouter;
import com.vlabs.llmgateway.usage.CostCalculator;
import com.vlabs.llmgateway.usage.UsageRecord;
import com.vlabs.llmgateway.usage.UsageService;

/** Runs the gateway against fake Ollama and Gemini servers. Uses no real quota. */
class GatewayFlowTest {

    private static final String GEMINI_URL = "/v1beta/models/gemini-3.5-flash-lite:generateContent";
    private static final String OLLAMA_OK = """
            {"model":"qwen3.5:4b","message":{"role":"assistant","content":"Hi from Ollama"},
             "done":true,"prompt_eval_count":17,"eval_count":10}""";
    private static final String GEMINI_OK = """
            {"candidates":[{"content":{"parts":[{"text":"Hi from Gemini"}],"role":"model"},"finishReason":"STOP"}],
             "usageMetadata":{"promptTokenCount":5,"candidatesTokenCount":9,"totalTokenCount":14}}""";

    private final WireMockServer ollama = new WireMockServer(options().dynamicPort());
    private final WireMockServer gemini = new WireMockServer(options().dynamicPort());
    private final RecordingUsage usage = new RecordingUsage();
    private int ollamaPort;
    private int geminiPort;
    private ProviderRouter router;
    private ResponseCache cache;
    private ChatService service;

    @BeforeEach
    void start() {
        ollama.start();
        gemini.start();
        // Saved now, because a stopped WireMock server no longer reports its port.
        ollamaPort = ollama.port();
        geminiPort = gemini.port();
        ollamaReturns(200, OLLAMA_OK);
        geminiReturns(200, GEMINI_OK);
        service = gateway("test-key");
    }

    @AfterEach
    void stop() {
        ollama.stop();
        gemini.stop();
    }

    @Test
    void usesOllamaFirst() {
        ChatReply reply = service.chat(ask("hello"));

        assertEquals("Hi from Ollama", reply.answer());
        assertEquals("ollama", reply.provider());
        assertEquals(17, reply.inputTokens());
        assertEquals(10, reply.outputTokens());
        assertFalse(reply.fallback());
        assertNull(reply.fallbackReason());
        gemini.verify(0, postRequestedFor(anyUrl()));
    }

    @Test
    void acceptsAnAnswerWithoutTokenCounts() {
        ollamaReturns(200, "{\"message\":{\"content\":\"Hi\"},\"done\":true}");

        ChatReply reply = service.chat(ask("hello"));

        assertEquals("ollama", reply.provider());
        assertEquals(0, reply.inputTokens());
    }

    @Test
    void fallsBackToGeminiWhenOllamaIsStopped() {
        ollama.stop();

        ChatReply reply = service.chat(ask("hello"));

        assertEquals("Hi from Gemini", reply.answer());
        assertEquals("gemini", reply.provider());
        assertTrue(reply.fallback());
        assertTrue(reply.fallbackReason().contains("not running"));
        gemini.verify(postRequestedFor(urlEqualTo(GEMINI_URL)).withHeader("x-goog-api-key", equalTo("test-key")));
    }

    @Test
    void fallsBackWhenOllamaIsStuck() {
        ollama.stubFor(post(anyUrl()).willReturn(aResponse().withStatus(200).withBody(OLLAMA_OK).withFixedDelay(3000)));

        assertEquals("gemini", service.chat(ask("hello")).provider());
    }

    @Test
    void fallsBackWhenTheModelIsNotDownloaded() {
        ollamaReturns(404, "{\"error\":\"model 'qwen3.5:4b' not found\"}");

        ChatReply reply = service.chat(ask("hello"));

        assertEquals("gemini", reply.provider());
        assertTrue(reply.fallbackReason().contains("ollama pull qwen3.5:4b"));
    }

    @Test
    void doesNotFallBackOnABadRequest() {
        ollamaReturns(400, "{\"error\":\"bad option\"}");

        assertThrows(ProviderRejectedException.class, () -> service.chat(ask("hello")));
        gemini.verify(0, postRequestedFor(anyUrl()));
    }

    @Test
    void neverCallsTheCloudWhenAllowCloudIsFalse() {
        ollama.stop();
        ChatRequest localOnly = new ChatRequest(List.of(new ChatMessage("user", "private")), null, null, false, null);

        NoProviderAvailableException e =
                assertThrows(NoProviderAvailableException.class, () -> service.chat(localOnly));

        assertTrue(e.reasons().get("gemini").contains("allowCloud"));
        gemini.verify(0, postRequestedFor(anyUrl()));
    }

    @Test
    void answersARepeatedPromptFromTheCache() {
        service.chat(ask("same question"));
        ollama.stop();

        ChatReply reply = service.chat(ask("same question"));

        assertTrue(reply.cached());
        assertEquals("ollama", reply.provider());
        assertEquals(2, usage.records.size());
        gemini.verify(0, postRequestedFor(anyUrl()));
    }

    @Test
    void noCacheAsksTheProviderAgain() {
        service.chat(ask("same question"));
        service.chat(new ChatRequest(List.of(new ChatMessage("user", "same question")), null, null, null, true));

        ollama.verify(2, postRequestedFor(urlEqualTo("/api/chat")));
    }

    @Test
    void skippingTheCacheReplacesTheSavedAnswer() {
        service.chat(ask("same question"));
        ollama.stop();
        service.chat(new ChatRequest(List.of(new ChatMessage("user", "same question")), null, null, null, true));

        ChatReply reply = service.chat(ask("same question"));

        assertTrue(reply.cached());
        assertEquals("gemini", reply.provider());
    }

    @Test
    void clearingTheCacheRemovesEveryAnswer() {
        service.chat(ask("first"));
        service.chat(ask("second"));

        assertEquals(2, cache.clear());

        assertFalse(service.chat(ask("first")).cached());
        assertFalse(service.chat(ask("second")).cached());
    }

    @Test
    void stopsCallingOllamaAfterThreeFailuresThenRecovers() throws InterruptedException {
        ollamaReturns(500, "{}");
        for (int i = 0; i < 5; i++) {
            assertEquals("gemini", service.chat(ask("question " + i)).provider());
        }
        ollama.verify(3, postRequestedFor(anyUrl()));
        assertEquals("OPEN", router.states().get("ollama").name());

        ollamaReturns(200, OLLAMA_OK);
        Thread.sleep(1200);

        assertEquals("ollama", service.chat(ask("after restart")).provider());
        assertEquals("CLOSED", router.states().get("ollama").name());
    }

    @Test
    void reportsTheWaitTimeWhenGeminiIsOutOfQuota() {
        ollama.stop();
        geminiReturns(429, "{\"error\":{\"code\":429,\"details\":[{\"retryDelay\": \"34.2s\"}]}}");

        NoProviderAvailableException e =
                assertThrows(NoProviderAvailableException.class, () -> service.chat(ask("hello")));

        assertEquals(Duration.ofSeconds(35), e.retryAfter());
        assertTrue(e.reasons().get("gemini").contains("limit reached"));
    }

    @Test
    void explainsAMissingOrInvalidGeminiKey() {
        ollama.stop();
        NoProviderAvailableException missing =
                assertThrows(NoProviderAvailableException.class, () -> gateway("").chat(ask("hello")));
        assertTrue(missing.reasons().get("gemini").contains("GEMINI_API_KEY is not set"));

        geminiReturns(400, "{\"error\":{\"details\":[{\"reason\":\"API_KEY_INVALID\"}]}}");
        NoProviderAvailableException invalid =
                assertThrows(NoProviderAvailableException.class, () -> gateway("wrong").chat(ask("hello")));
        assertTrue(invalid.reasons().get("gemini").contains("refused the API key"));
    }

    @Test
    void translatesTheConversationForGemini() {
        ollama.stop();
        service.chat(new ChatRequest(List.of(
                new ChatMessage("system", "Be brief"),
                new ChatMessage("user", "Hi"),
                new ChatMessage("assistant", "Hello"),
                new ChatMessage("user", "Bye")), 0.2, 50, null, null));

        gemini.verify(postRequestedFor(urlEqualTo(GEMINI_URL))
                .withRequestBody(containing("\"systemInstruction\":{\"parts\":[{\"text\":\"Be brief\"}]}"))
                .withRequestBody(containing("\"role\":\"model\""))
                .withRequestBody(containing("\"maxOutputTokens\":50")));
    }

    @Test
    void tracksCost() {
        ollama.stop();
        service.chat(ask("hello"));

        ChatReply reply = service.chat(ask("hello again"));

        // 5 input tokens at $0.30 per 1M plus 9 output tokens at $2.50 per 1M
        assertEquals(0, new BigDecimal("0.000024").compareTo(reply.paidTierCostUsd()));
        assertEquals(0, BigDecimal.ZERO.compareTo(reply.actualCostUsd()));
        assertEquals(2, usage.records.size());
    }

    private void ollamaReturns(int status, String body) {
        ollama.stubFor(post(anyUrl()).willReturn(aResponse().withStatus(status)
                .withHeader("Content-Type", "application/json").withBody(body)));
    }

    private void geminiReturns(int status, String body) {
        gemini.stubFor(post(anyUrl()).willReturn(aResponse().withStatus(status)
                .withHeader("Content-Type", "application/json").withBody(body)));
    }

    private static ChatRequest ask(String question) {
        return new ChatRequest(List.of(new ChatMessage("user", question)), null, null, null, null);
    }

    /** Builds the gateway by hand, without starting Spring. */
    private ChatService gateway(String apiKey) {
        GatewayProperties properties = new GatewayProperties(
                List.of("ollama", "gemini"),
                true,
                new GatewayProperties.Ollama("http://127.0.0.1:" + ollamaPort, "qwen3.5:4b", false, "10m",
                        Duration.ofMillis(500), Duration.ofSeconds(1)),
                new GatewayProperties.Gemini("http://127.0.0.1:" + geminiPort, "gemini-3.5-flash-lite", apiKey,
                        Duration.ofSeconds(1), Duration.ofSeconds(1), false),
                List.of(),
                new GatewayProperties.Cache(Duration.ofHours(1), 100),
                new GatewayProperties.Breaker(3, Duration.ofSeconds(1)),
                List.of(new GatewayProperties.Price("gemini-3.5-flash-lite", LocalDate.of(2026, 1, 1),
                        new BigDecimal("0.30"), new BigDecimal("2.50"))));
        GatewayConfig config = new GatewayConfig();
        Clock clock = Clock.fixed(Instant.parse("2026-12-30T12:00:00Z"), ZoneOffset.UTC);
        ProviderCatalog catalog = new ProviderCatalog(
                List.of(new OllamaProvider(config.ollamaClient(RestClient.builder(), properties), properties),
                        new GeminiProvider(config.geminiClient(RestClient.builder(), properties), properties)),
                RestClient.builder(), properties);
        router = new ProviderRouter(catalog, config.circuitBreakers(properties), properties);
        cache = new ResponseCache(properties);
        return new ChatService(cache, router, new CostCalculator(properties, catalog, clock),
                usage, clock, properties);
    }

    private static class RecordingUsage extends UsageService {

        private final List<UsageRecord> records = new ArrayList<>();

        RecordingUsage() {
            super(null);
        }

        @Override
        public void save(UsageRecord record) {
            records.add(record);
        }
    }
}
