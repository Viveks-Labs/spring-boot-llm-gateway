package com.vlabs.llmgateway.api;

/** Names, explanations and requests for the Examples dropdown in Swagger UI. */
final class ApiExamples {

    static final String SKIP_CACHE = "Ask Question - Skip Cache";

    static final String SKIP_CACHE_OUTCOMES = """
            Always asks a model directly. Saved answers are ignored. The new answer is then saved.

            **What you will see**

            - **Ollama running:** 200, `provider: ollama`, `cached: false`, `fallback: false`
            - **Ollama down, Gemini working:** 200, `provider: gemini`, `cached: false`, `fallback: true`, \
            and `fallbackReason` says what went wrong with Ollama
            - **Ollama running, Gemini down:** 200, `provider: ollama`. Gemini is not needed
            - **Both down:** 503, and `providers` lists the reason for each one

            After 3 Ollama failures in a row, Ollama is skipped for 15 seconds and then tried again.
            """;

    static final String SKIP_CACHE_REQUEST = """
            {
              "messages": [
                { "role": "user", "content": "Explain DNS in one sentence" }
              ],
              "noCache": true
            }""";

    static final String WITH_CACHE = "Ask Question - With Cache";

    static final String WITH_CACHE_OUTCOMES = """
            Uses a saved answer if this exact question was answered in the last hour. Otherwise asks a model.

            **What you will see**

            - **No saved answer:** 200, `cached: false`. Ollama answers, or Gemini if Ollama is down. \
            The answer is saved
            - **Saved answer:** 200, `cached: true`, almost instantly. No model is called, \
            so this works even if Ollama and Gemini are both down
            - **No saved answer and both down:** 503

            With `cached: true`, `provider` shows who wrote the saved answer, not who is running now.
            To start fresh, run DELETE /v1/cache.
            """;

    static final String WITH_CACHE_REQUEST = """
            {
              "messages": [
                { "role": "user", "content": "Explain DNS in one sentence" }
              ]
            }""";

    static final String OLLAMA_ONLY = "Ask Question - Ollama no Gemini";

    static final String OLLAMA_ONLY_OUTCOMES = """
            `allowCloud: false` means this question is never sent to Gemini or any other online service. \
            Use it for private text.

            **What you will see**

            - **Ollama running:** 200, `provider: ollama`, `cached: false`
            - **Ollama down:** 503, even if Gemini is working. Nothing is sent online, \
            and `providers` shows that Gemini was skipped because allowCloud is false

            `noCache` is also true here, so a saved answer cannot hide the result of the test.
            """;

    static final String OLLAMA_ONLY_REQUEST = """
            {
              "messages": [
                { "role": "user", "content": "Explain DNS in one sentence" }
              ],
              "allowCloud": false,
              "noCache": true
            }""";

    private ApiExamples() {
    }
}
