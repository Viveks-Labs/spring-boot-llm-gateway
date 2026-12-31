package com.vlabs.llmgateway.api;

import java.util.Map;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vlabs.llmgateway.cache.ResponseCache;
import com.vlabs.llmgateway.routing.ProviderRouter;
import com.vlabs.llmgateway.usage.UsageService;
import com.vlabs.llmgateway.usage.UsageSummary;

/**
 * The gateway's web APIs. Applications call these, and never need to know which AI model is behind them.
 *
 * <p>This class is a thin layer: each method passes the work to another class. Most of what you see here
 * describes the APIs for Swagger.
 *
 * <ul>
 * <li>{@code @PostMapping}, {@code @GetMapping}, {@code @DeleteMapping}: the address and HTTP method</li>
 * <li>{@code @Operation}, {@code @ApiResponse}: the explanations shown in Swagger</li>
 * <li>{@code @Valid}: checks the request before the method runs, and returns HTTP 400 if it is wrong</li>
 * </ul>
 */
@RestController
@RequestMapping("/v1")
@Tag(name = "Gateway", description = "Chat with the models and see how they are used")
public class GatewayController {

    private final ChatService chat;
    private final UsageService usage;
    private final ProviderRouter router;
    private final ResponseCache cache;

    public GatewayController(ChatService chat, UsageService usage, ProviderRouter router,
                             ResponseCache cache) {
        this.chat = chat;
        this.usage = usage;
        this.router = router;
        this.cache = cache;
    }

    @Operation(summary = "Ask a question",
            description = "Tries Ollama first, then Gemini. Choose an example to see what it tests and what to expect.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = ChatRequest.class),
                    examples = {
                            @ExampleObject(name = ApiExamples.SKIP_CACHE,
                                    description = ApiExamples.SKIP_CACHE_OUTCOMES,
                                    value = ApiExamples.SKIP_CACHE_REQUEST),
                            @ExampleObject(name = ApiExamples.WITH_CACHE,
                                    description = ApiExamples.WITH_CACHE_OUTCOMES,
                                    value = ApiExamples.WITH_CACHE_REQUEST),
                            @ExampleObject(name = ApiExamples.OLLAMA_ONLY,
                                    description = ApiExamples.OLLAMA_ONLY_OUTCOMES,
                                    value = ApiExamples.OLLAMA_ONLY_REQUEST)
                    })))
    @ApiResponse(responseCode = "200", description = "The answer, and which provider gave it")
    @ApiResponse(responseCode = "400", description = "The request is invalid or was rejected by the provider",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "No provider could answer. The providers field says why",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/chat")
    public ChatReply chat(@Valid @RequestBody ChatRequest request) {
        return chat.chat(request);
    }

    @Operation(summary = "Clear the cache",
            description = "Removes every saved answer. The next question goes to a model. Usage totals are kept.")
    @DeleteMapping("/cache")
    public CacheCleared clearCache() {
        return new CacheCleared(cache.clear());
    }

    @Operation(summary = "Show usage and cost", description = "Totals since the database was created.")
    @GetMapping("/usage")
    public UsageSummary usage() {
        return usage.summary();
    }

    @Operation(summary = "Show provider status",
            description = "CLOSED means normal, OPEN means paused after failures, HALF_OPEN means being tested.")
    @GetMapping("/providers")
    public Map<String, CircuitBreaker.State> providers() {
        return router.states();
    }
}
