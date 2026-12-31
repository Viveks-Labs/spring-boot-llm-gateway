# Code guide

This page explains how the code works.

[Back to the main page](../README.md) | Previous: [API guide](api-guide.md) | Next:
[Switch or add a model](add-a-model.md)

- [The main idea](#the-main-idea)
- [How this project is organized](#how-this-project-is-organized)
- [Follow one question through the code](#follow-one-question-through-the-code)
- [The important parts](#the-important-parts)
- [Where each library is used](#where-each-library-is-used)
- [The tests](#the-tests)

## The main idea

Everything is built around one small interface, `AiProvider`:

```java
public interface AiProvider {

    String name();       // "ollama", "gemini", ...
    String model();      // the model it uses
    boolean cloud();     // does the question leave this computer?
    boolean billed();    // does it cost money?

    AiResponse chat(AiRequest request);

}
```

Each AI service has a class that implements it. The class knows that service's address, login and JSON format, and turns
its reply into an `AiResponse`.

**The rest of the code knows only this interface.** The router, the cache, the cost tracking and the APIs have no idea
whether Ollama or Gemini is behind it. That is why you can switch or add a model without changing them.

## How this project is organized

```
src/main/java/com/vlabs/llmgateway
|
|-- LlmGatewayApplication.java      starts the app
|
|-- api/                            what applications can call
|   |-- GatewayController.java      the APIs, and their descriptions for Swagger
|   |-- ChatService.java            answers one question, from start to finish
|   |-- ApiExceptionHandler.java    turns errors into readable JSON
|   |-- ApiExamples.java            the ready-made examples in Swagger
|   `-- ChatRequest, ChatReply, CacheCleared
|
|-- routing/                        decides who answers
|   |-- ProviderRouter.java         asks each provider in turn until one answers
|   `-- RoutedResponse, NoProviderAvailableException
|
|-- provider/                       talks to the AI services
|   |-- AiProvider.java             the interface that every AI service implements
|   |-- OllamaProvider.java         the model on this computer
|   |-- GeminiProvider.java         Google's model
|   |-- OpenAiCompatibleProvider.java   any service that uses OpenAI's format
|   |-- ProviderCatalog.java        which providers are in use, and in what order
|   `-- AiRequest, AiResponse, ChatMessage, ProviderUnavailableException, ProviderRejectedException
|
|-- cache/
|   `-- ResponseCache.java          saved answers
|
|-- usage/                          tokens and cost
|   |-- CostCalculator.java         works out the cost
|   |-- UsageService.java           saves usage and adds up the totals
|   |-- UsageRecord.java            one row in the database
|   `-- UsageRepository, UsageSummary
|
`-- config/
    |-- GatewayProperties.java      the settings from application.yml
    |-- GatewayConfig.java          creates the HTTP clients, circuit breakers and clock
    `-- OpenApiConfig.java          the title shown in Swagger

src/main/resources
|-- application.yml                 all settings, each one explained
`-- static/index.html               the chat page
```

**Start reading here:**

1. `ChatService.java`: the whole flow in one short class
2. `ProviderRouter.java`: how the switch works
3. `OllamaProvider.java`: how one AI service is called

Every main class has comments that explain what it does and why.

## Follow one question through the code

Ollama is stopped, and you ask: **"Explain DNS in one sentence"**

1. **`GatewayController`** receives `POST /v1/chat`. Spring checks the request first: `messages` must not be empty.
2. **`ChatService`** asks `ResponseCache` whether this question was answered before. It was not.
3. **`ProviderRouter`** starts with the first provider, `ollama`. It asks its circuit breaker for permission, and calls
   `OllamaProvider`.
4. **`OllamaProvider`** tries to connect. Nothing answers within half a second, so it throws
   `ProviderUnavailableException`.
5. **`ProviderRouter`** writes down the reason and goes on to `gemini`. If the question were private
   (`allowCloud: false`), it would skip Gemini, and the user would get an error 503.
6. **`GeminiProvider`** sends the question in Gemini's format, and turns the reply into an `AiResponse`.
7. **`ChatService`** saves the answer in the cache.
8. **`CostCalculator`** works out the cost from the tokens.
9. **`UsageService`** saves one row in the database.
10. The reply goes back with `"provider": "gemini"`, `"fallback": true` and the reason.

If you ask the same question again, steps 3 to 7 are skipped, and the saved answer is returned at once.

## The important parts

### The switch: ProviderRouter

This is the heart of the gateway, shortened a little:

```java
for (AiProvider provider : providers) {
    if (provider.cloud() && !allowCloud) {
        reasons.put(name, "Skipped because allowCloud is false");
        continue;
    }
    try {
        AiResponse response = breakers.circuitBreaker(name).executeSupplier(() -> provider.chat(request));
        return new RoutedResponse(response, provider.cloud(), reasons);
    } catch (ProviderUnavailableException e) {
        reasons.put(name, e.getMessage());       // remember why, and try the next one
    }
}
throw new NoProviderAvailableException(reasons, retryAfter);
```

The two exceptions decide what happens next:

- **`ProviderUnavailableException`:** the provider has a problem, such as being stopped or out of free requests. **Try the
  next one.**
- **`ProviderRejectedException`:** the request has a problem. Another provider would reject it too, so **tell the user.**

### The circuit breaker: don't wait for something that is broken

If Ollama hangs, a question could wait two minutes before Gemini gets it. Without a circuit breaker, that would happen to
every question.

The circuit breaker counts failures. After three in a row, it skips the provider for 15 seconds, and then lets one
question through as a test. The numbers are in `application.yml`:

```yaml
  circuit-breaker:
    failures-to-open: 3
    retry-after: 15s
```

### The cache: ResponseCache

Answers are kept in memory for one hour, up to 1,000 of them. The question, the whole conversation and the settings are
turned into one short key with SHA-256. The same input always gives the same key, so finding a saved answer is quick.

### Prices and cost: CostCalculator

AI services charge by **token**, which is a small piece of text, about three quarters of an English word. The formula is:

```
cost = (input tokens x input price + output tokens x output price) / 1,000,000
```

The prices are in `application.yml`:

```yaml
  pricing:
    - model: gemini-3.5-flash-lite
      effective-from: "2026-01-01"
      input-per-million: 0.30
      output-per-million: 2.50
```

A model can have several entries with different dates. That way you can add a future price change in advance, and the
gateway starts using it on the right day. **Prices change, so check them** on the service's own page.

The gateway records two costs. The **actual** cost is what you pay, which is 0 for Ollama and the free Gemini plan. The
**paid-tier** cost is what the same tokens would cost at normal prices, which shows what you save.

### Settings: GatewayProperties and ProviderCatalog

`GatewayProperties` holds the settings from `application.yml` as Java objects. `ProviderCatalog` creates the providers
named in `provider-order` and checks their settings. If something is wrong, the app stops at startup and says what to fix,
instead of failing later on a user's question.

### Keys stay secret

- They come from environment variables, not from the code.
- They are sent in a header, never in an address.
- `toString()` in the settings classes shows `***`, so a log line can't contain a key.

## Where each library is used

| Library | Used in | For |
|---|---|---|
| Spring Web MVC | `GatewayController` | The APIs, and serving the chat page |
| Spring RestClient | `GatewayConfig` and the provider classes | Calling the AI services |
| Spring Validation | `ChatRequest`, `ChatMessage` | Checking requests, with annotations such as `@NotEmpty` |
| Spring Data JPA, H2 | `UsageRecord`, `UsageRepository` | Saving and adding up usage |
| Spring Boot Actuator | No code needed | `/actuator/health` |
| Caffeine | `ResponseCache` | Saved answers with a time limit and a size limit |
| Resilience4j | `GatewayConfig`, `ProviderRouter` | The circuit breaker |
| springdoc-openapi | `GatewayController`, `OpenApiConfig` | The Swagger page |
| JUnit, WireMock | `src/test` | Tests against fake AI servers |

## The tests

WireMock starts a small web server that pretends to be Ollama or Gemini, and returns whatever the test tells it to. That
makes it possible to test situations that are hard to create for real:

```java
@Test
void fallsBackToGeminiWhenOllamaIsStopped() {
    ollama.stop();

    ChatReply reply = service.chat(ask("hello"));

    assertEquals("gemini", reply.provider());
    assertTrue(reply.fallback());
}
```

---

Next: [Switch or add a model](add-a-model.md)
