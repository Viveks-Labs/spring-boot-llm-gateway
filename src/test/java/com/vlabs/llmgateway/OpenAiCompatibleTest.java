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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.vlabs.llmgateway.config.GatewayConfig;
import com.vlabs.llmgateway.config.GatewayProperties;
import com.vlabs.llmgateway.provider.AiProvider;
import com.vlabs.llmgateway.provider.AiRequest;
import com.vlabs.llmgateway.provider.AiResponse;
import com.vlabs.llmgateway.provider.ChatMessage;
import com.vlabs.llmgateway.provider.ProviderCatalog;
import com.vlabs.llmgateway.provider.ProviderUnavailableException;
import com.vlabs.llmgateway.routing.NoProviderAvailableException;
import com.vlabs.llmgateway.routing.ProviderRouter;
import com.vlabs.llmgateway.routing.RoutedResponse;
import com.vlabs.llmgateway.usage.CostCalculator;

/** Services added only through gateway.openai-compatible, against a fake server. */
class OpenAiCompatibleTest {

    private static final String OK = """
            {"choices":[{"message":{"role":"assistant","content":"Hi from Groq"},"finish_reason":"stop"}],
             "usage":{"prompt_tokens":1000,"completion_tokens":100,"total_tokens":1100}}""";
    private static final AiRequest QUESTION = new AiRequest(List.of(new ChatMessage("user", "hello")), 0.5, 50);

    private final WireMockServer groq = new WireMockServer(options().dynamicPort());
    private String groqUrl;

    @BeforeEach
    void start() {
        groq.start();
        groqUrl = "http://127.0.0.1:" + groq.port() + "/openai/v1";
        groqReturns(200, OK);
    }

    @AfterEach
    void stop() {
        groq.stop();
    }

    @Test
    void answersWhenTheProviderBeforeItIsDown() {
        RoutedResponse routed = router(List.of("ollama", "groq"), service("groq", "key", true)).route(QUESTION, true);

        assertEquals("groq", routed.response().provider());
        assertEquals("Hi from Groq", routed.response().text());
        assertEquals(1000, routed.response().inputTokens());
        assertEquals(100, routed.response().outputTokens());
        assertTrue(routed.cloud());
        assertTrue(routed.passedOver().containsKey("ollama"));
        groq.verify(postRequestedFor(urlEqualTo("/openai/v1/chat/completions"))
                .withHeader("Authorization", equalTo("Bearer key"))
                .withRequestBody(containing("\"model\":\"test-model\""))
                .withRequestBody(containing("\"max_tokens\":50")));
    }

    @Test
    void staysOffUntilItIsInTheProviderOrder() {
        // No key, no model and no cloud setting: none of it matters while the service is off.
        GatewayProperties.OpenAiCompatible unfinished = new GatewayProperties.OpenAiCompatible(
                "groq", groqUrl, null, null, null, false, "max_tokens", Duration.ofSeconds(1), Duration.ofSeconds(1));
        ProviderRouter router = router(List.of("ollama"), unfinished);

        assertThrows(NoProviderAvailableException.class, () -> router.route(QUESTION, true));
        assertFalse(router.states().containsKey("groq"));
        groq.verify(0, postRequestedFor(anyUrl()));
    }

    @Test
    void isSkippedWithAReasonWhenItsKeyIsMissing() {
        ProviderRouter router = router(List.of("groq"), service("groq", "", true));

        NoProviderAvailableException e =
                assertThrows(NoProviderAvailableException.class, () -> router.route(QUESTION, true));

        assertEquals("groq API key is not set", e.reasons().get("groq"));
        groq.verify(0, postRequestedFor(anyUrl()));
    }

    @Test
    void privateQuestionsGoOnlyToServicesOnThisPc() {
        ProviderRouter online = router(List.of("groq"), service("groq", "key", true));
        assertThrows(NoProviderAvailableException.class, () -> online.route(QUESTION, false));
        groq.verify(0, postRequestedFor(anyUrl()));

        RoutedResponse routed = router(List.of("lmstudio"), service("lmstudio", "", false)).route(QUESTION, false);
        assertEquals("lmstudio", routed.response().provider());
        assertFalse(routed.cloud());
    }

    @Test
    void refusesToStartWithUnsafeOrUnclearSettings() {
        assertStartFails("cloud is missing", List.of("groq"), service("groq", "key", null));
        assertStartFails("not configured", List.of("typo"), service("groq", "key", true));
        assertStartFails("already used", List.of("ollama"), service("ollama", "key", true));
        assertStartFails("twice", List.of("groq", "groq"), service("groq", "key", true));
        assertStartFails("no price for unpriced", List.of("groq"), new GatewayProperties.OpenAiCompatible(
                "groq", groqUrl, "unpriced", "key", true, true, "max_tokens", Duration.ofSeconds(1), Duration.ofSeconds(1)));
    }

    @Test
    void usesTheWaitTimeFromTheService() {
        groq.stubFor(post(anyUrl()).willReturn(aResponse().withStatus(429).withHeader("Retry-After", "7")));
        AiProvider provider = catalog(List.of("groq"), service("groq", "key", true)).get("groq");

        ProviderUnavailableException e =
                assertThrows(ProviderUnavailableException.class, () -> provider.chat(QUESTION));

        assertEquals(Duration.ofSeconds(7), e.retryAfter());
    }

    @Test
    void readsOtherReplyStyles() {
        AiProvider provider = catalog(List.of("groq"), service("groq", "key", true)).get("groq");

        groqReturns(200, "{\"choices\":[{\"message\":{\"content\":[{\"type\":\"text\",\"text\":\"In parts\"}]}}]}");
        assertEquals("In parts", provider.chat(QUESTION).text());

        groqReturns(200, "{\"choices\":[{\"message\":{\"content\":\"<think>hmm</think>\\n\\nThe answer\"}}]}");
        assertEquals("The answer", provider.chat(QUESTION).text());

        groqReturns(200, "{\"choices\":[{\"message\":{\"content\":\"No counts\"}}],\"usage\":{\"prompt_tokens\":null}}");
        assertEquals(0, provider.chat(QUESTION).inputTokens());

        groqReturns(200, "{\"error\":{\"message\":\"upstream failed\"}}");
        assertThrows(ProviderUnavailableException.class, () -> provider.chat(QUESTION));
    }

    @Test
    void chargesItsOwnPriceOnlyWhenBillingIsOn() {
        AiResponse answer = new AiResponse("Hi", "groq", "test-model", 1_000_000, 1_000_000);

        CostCalculator free = costs(service("groq", "key", true));
        assertEquals(0, BigDecimal.ZERO.compareTo(free.actualCost(answer, false)));
        assertEquals(0, new BigDecimal("3").compareTo(free.paidTierCost(answer)));

        CostCalculator paid = costs(new GatewayProperties.OpenAiCompatible("groq", groqUrl, "test-model", "key",
                true, true, "max_tokens", Duration.ofSeconds(1), Duration.ofSeconds(1)));
        assertEquals(0, new BigDecimal("3").compareTo(paid.actualCost(answer, false)));
        assertEquals(0, BigDecimal.ZERO.compareTo(paid.actualCost(answer, true)));
    }

    private void groqReturns(int status, String body) {
        groq.stubFor(post(anyUrl()).willReturn(aResponse().withStatus(status)
                .withHeader("Content-Type", "application/json").withBody(body)));
    }

    private GatewayProperties.OpenAiCompatible service(String name, String apiKey, Boolean cloud) {
        return new GatewayProperties.OpenAiCompatible(name, groqUrl, "test-model", apiKey, cloud, false,
                "max_tokens", Duration.ofSeconds(1), Duration.ofSeconds(1));
    }

    private static void assertStartFails(String message, List<String> order,
                                         GatewayProperties.OpenAiCompatible service) {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> catalog(order, service));
        assertTrue(e.getMessage().contains(message), e.getMessage());
    }

    private static ProviderRouter router(List<String> order, GatewayProperties.OpenAiCompatible service) {
        GatewayProperties properties = properties(order, service);
        return new ProviderRouter(catalog(order, service), new GatewayConfig().circuitBreakers(properties), properties);
    }

    private static CostCalculator costs(GatewayProperties.OpenAiCompatible service) {
        return new CostCalculator(properties(List.of("groq"), service), catalog(List.of("groq"), service),
                Clock.systemUTC());
    }

    private static ProviderCatalog catalog(List<String> order, GatewayProperties.OpenAiCompatible service) {
        return new ProviderCatalog(List.of(new StoppedOllama()), RestClient.builder(), properties(order, service));
    }

    private static GatewayProperties properties(List<String> order, GatewayProperties.OpenAiCompatible service) {
        return new GatewayProperties(order, true, null, null, List.of(service),
                new GatewayProperties.Cache(Duration.ofHours(1), 100),
                new GatewayProperties.Breaker(3, Duration.ofSeconds(1)),
                List.of(new GatewayProperties.Price("test-model", LocalDate.of(2026, 1, 1),
                        new BigDecimal("1"), new BigDecimal("2"))));
    }

    private static class StoppedOllama implements AiProvider {

        @Override
        public String name() {
            return "ollama";
        }

        @Override
        public String model() {
            return "local";
        }

        @Override
        public boolean cloud() {
            return false;
        }

        @Override
        public boolean billed() {
            return false;
        }

        @Override
        public AiResponse chat(AiRequest request) {
            throw new ProviderUnavailableException("Ollama is not running or timed out", null);
        }
    }
}
