package com.vlabs.llmgateway;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.vlabs.llmgateway.cache.ResponseCache;
import com.vlabs.llmgateway.usage.UsageRepository;

/** Starts the whole application, with an in-memory database and a fake Ollama. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LlmGatewayApplicationTests {

    private static final WireMockServer ollama = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    private int port;

    @Autowired
    private UsageRepository usageRepository;

    @Autowired
    private ResponseCache cache;

    @BeforeEach
    void startClean() {
        usageRepository.deleteAll();
        cache.clear();
    }

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        ollama.start();
        ollama.stubFor(post(anyUrl()).willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""
                {"message":{"role":"assistant","content":"Hi"},"prompt_eval_count":17,"eval_count":10}""")));
        registry.add("gateway.ollama.base-url", ollama::baseUrl);
        registry.add("gateway.gemini.api-key", () -> "");
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:test;DB_CLOSE_DELAY=-1");
    }

    @AfterAll
    static void stop() {
        ollama.stop();
    }

    @Test
    void answersAndRecordsUsage() throws Exception {
        String body = "{\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}";

        HttpResponse<String> first = send(HttpRequest.newBuilder().POST(HttpRequest.BodyPublishers.ofString(body)), "/v1/chat");
        assertEquals(200, first.statusCode(), first.body());
        assertTrue(first.body().contains("\"provider\":\"ollama\""), first.body());

        HttpResponse<String> second = send(HttpRequest.newBuilder().POST(HttpRequest.BodyPublishers.ofString(body)), "/v1/chat");
        assertTrue(second.body().contains("\"cached\":true"), second.body());

        HttpResponse<String> usage = send(HttpRequest.newBuilder(), "/v1/usage");
        assertEquals(200, usage.statusCode(), usage.body());
        assertTrue(usage.body().contains("\"requests\":2"), usage.body());
        assertTrue(usage.body().contains("\"cacheHits\":1"), usage.body());
    }

    @Test
    void clearsTheCache() throws Exception {
        String body = "{\"messages\":[{\"role\":\"user\",\"content\":\"clear me\"}],\"noCache\":true}";
        send(HttpRequest.newBuilder().POST(HttpRequest.BodyPublishers.ofString(body)), "/v1/chat");

        HttpResponse<String> first = send(HttpRequest.newBuilder().DELETE(), "/v1/cache");
        assertEquals(200, first.statusCode(), first.body());
        assertFalse(first.body().contains("\"clearedAnswers\":0"), first.body());

        HttpResponse<String> second = send(HttpRequest.newBuilder().DELETE(), "/v1/cache");
        assertTrue(second.body().contains("\"clearedAnswers\":0"), second.body());
    }

    @Test
    void explainsAnInvalidRequest() throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder()
                .POST(HttpRequest.BodyPublishers.ofString("{\"messages\":[]}")), "/v1/chat");

        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("messages"), response.body());
    }

    @Test
    void healthIsUp() throws Exception {
        assertEquals(200, send(HttpRequest.newBuilder(), "/actuator/health").statusCode());
    }

    @Test
    void homePageIsTheChat() throws Exception {
        HttpResponse<String> page = send(HttpRequest.newBuilder(), "/");

        assertEquals(200, page.statusCode());
        assertTrue(page.body().contains("Test all APIs here"));
        assertTrue(page.body().contains("https://vivek.id"));
        assertTrue(page.body().contains("href=\"/swagger-ui.html\" target=\"_blank\""));
    }

    @Test
    void swaggerIsAvailable() throws Exception {
        HttpResponse<String> document = send(HttpRequest.newBuilder(), "/v3/api-docs");
        assertEquals(200, document.statusCode(), document.body());
        assertTrue(document.body().contains("\"openapi\":\"3.1"), document.body());
        assertTrue(document.body().contains("/v1/cache"), document.body());
        assertTrue(document.body().contains("Ask Question - Skip Cache"), document.body());
        assertTrue(document.body().contains("Ask Question - With Cache"), document.body());
        assertTrue(document.body().contains("Ask Question - Ollama no Gemini"), document.body());

        assertEquals(200, send(HttpRequest.newBuilder(), "/swagger-ui/index.html").statusCode());
    }

    private HttpResponse<String> send(HttpRequest.Builder request, String path)
            throws IOException, InterruptedException {
        return HttpClient.newHttpClient().send(
                request.uri(URI.create("http://127.0.0.1:" + port + path))
                        .header("Content-Type", "application/json").build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
