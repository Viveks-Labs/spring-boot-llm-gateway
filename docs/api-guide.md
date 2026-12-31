# API guide

This page explains every API: what to send, what comes back, and when to use each flag.

[Back to the main page](../README.md) | Previous: [Test on your computer](test-local.md) | Next:
[Code guide](code-guide.md)

- [POST /v1/chat](#post-v1chat-ask-a-question)
- [The two flags](#the-two-flags-allowcloud-and-nocache)
- [GET /v1/usage](#get-v1usage-usage-and-cost)
- [GET /v1/providers](#get-v1providers-the-state-of-each-model)
- [DELETE /v1/cache](#delete-v1cache-clear-the-cache)
- [Health check and API description](#health-check-and-api-description)
- [Errors](#errors)

The address is `http://127.0.0.1:8080`. The easiest way to try the APIs is
[Swagger](http://127.0.0.1:8080/swagger-ui.html).

A **provider** is an AI service that can answer, such as `ollama` or `gemini`.

## POST /v1/chat: ask a question

### What to send

```json
{
  "messages": [
    { "role": "system", "content": "Answer in one short sentence." },
    { "role": "user", "content": "What is the capital of France?" },
    { "role": "assistant", "content": "Paris." },
    { "role": "user", "content": "And of Japan?" }
  ],
  "temperature": 0.2,
  "maxTokens": 100,
  "allowCloud": true,
  "noCache": false
}
```

| Field | Required | Meaning |
|---|---|---|
| `messages` | Yes | The conversation so far, oldest first |
| `messages[].role` | Yes | `system`: instructions for the model. `user`: the person asking. `assistant`: an earlier answer |
| `messages[].content` | Yes | The text |
| `temperature` | No | From 0 to 2. A low number gives focused answers, a high number gives more varied ones |
| `maxTokens` | No | The longest answer allowed. 100 tokens are about 75 English words |
| `allowCloud` | No | May the question go to online models? Default: `true` |
| `noCache` | No | Ignore saved answers? Default: `false` |

For a single question, send one message with the role `user`.

**The gateway does not remember earlier questions.** For a follow-up question, send the earlier messages too, as in the
example. Without them, "And of Japan?" would make no sense to the model.

### What comes back

```json
{
  "answer": "Tokyo.",
  "provider": "gemini",
  "model": "gemini-3.5-flash-lite",
  "cached": false,
  "fallback": true,
  "fallbackReason": "ollama: Ollama is not running or timed out",
  "passedOver": { "ollama": "Ollama is not running or timed out" },
  "sentOnline": true,
  "inputTokens": 5,
  "outputTokens": 9,
  "latencyMs": 820,
  "actualCostUsd": 0,
  "paidTierCostUsd": 0.00002400
}
```

| Field | Meaning |
|---|---|
| `answer` | The answer |
| `provider`, `model` | Who wrote it |
| `cached` | `true`: this is a saved answer, and no model was asked |
| `fallback` | `true`: the first provider could not answer, so another one did |
| `fallbackReason` | Why, as text. `null` when the first provider answered |
| `passedOver` | The same, as a list: each provider that was tried or skipped first, with the reason |
| `sentOnline` | `true`: the question was sent to an online service this time |
| `inputTokens`, `outputTokens` | The size of the question and of the answer |
| `latencyMs` | How long it took, in milliseconds |
| `actualCostUsd` | What you pay. 0 for local models and free plans |
| `paidTierCostUsd` | What the same tokens would cost at normal prices. Local models are compared with Gemini |

## The two flags: allowCloud and noCache

### allowCloud: where may the question go?

Online services are useful, but some questions should never leave your computer. This flag decides.

| Situation | `allowCloud: true` (default) | `allowCloud: false` |
|---|---|---|
| Ollama is running | Ollama answers | Ollama answers |
| Ollama is stopped | Gemini answers | **Error 503.** Nothing is sent online |

**Use `false` for private text**, such as customer data, contracts or passwords. You get an error instead of a leak.

To make this the normal behavior, set `allow-cloud-by-default: false` in `application.yml`. A request can still set
`allowCloud: true`.

The gateway knows which services are online from their `cloud` setting. See
[Switch or add a model](add-a-model.md#the-cloud-setting-protects-private-questions).

### noCache: may the answer be a saved one?

| | `noCache: false` (default) | `noCache: true` |
|---|---|---|
| Looks for a saved answer | Yes | **No**, always asks a model |
| Saves the new answer | Yes | Yes, and it replaces the older one |

**Use the default** for questions that are asked often. It is faster and uses none of your free requests.

**Use `true`** when you want a fresh answer, or when you test which model answers.

It affects only this one request. It does not empty the cache: that is what
[DELETE /v1/cache](#delete-v1cache-clear-the-cache) does.

### Good to know about the cache

- An answer is kept for one hour. You can change this with `cache.ttl` in `application.yml`.
- A saved answer is used only if the **whole conversation** and its settings are exactly the same. One different word
  makes it a new question.
- `provider` shows who wrote the saved answer, not who is running now. So you may see `gemini` with `cached: true` while
  Ollama is running.

## GET /v1/usage: usage and cost

```json
{
  "requests": 12,
  "cacheHits": 3,
  "cacheHitRate": 0.25,
  "fallbacks": 2,
  "actualCostUsd": 0,
  "paidTierCostUsd": 0.00041200,
  "savedUsd": 0.00041200,
  "providers": [
    {
      "provider": "gemini",
      "requests": 2,
      "inputTokens": 14,
      "outputTokens": 40,
      "actualCostUsd": 0,
      "paidTierCostUsd": 0.00010420
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `requests` | Answered questions, including saved answers |
| `cacheHits`, `cacheHitRate` | How many came from the cache. 0.25 means a quarter |
| `fallbacks` | How often the first provider could not answer |
| `actualCostUsd` | What you paid |
| `paidTierCostUsd` | What the same answers would cost at normal prices |
| `savedUsd` | The difference |
| `providers` | The same numbers for each provider. Saved answers are not included here |

The totals are kept in a small database in the `data` folder, so they survive a restart. Delete that folder, while the
gateway is stopped, to start from zero. Questions and answers are never stored there.

## GET /v1/providers: the state of each model

```json
{ "ollama": "CLOSED", "gemini": "CLOSED" }
```

They are listed in the order in which they are asked. The words come from electrical circuits:

| State | Meaning |
|---|---|
| `CLOSED` | **Normal.** Questions go to this provider |
| `OPEN` | **Paused.** It failed three times in a row, so it is skipped for 15 seconds |
| `HALF_OPEN` | **Being tested.** One question is let through to see if it works again |

**`CLOSED` does not mean that the provider is stopped.** It also does not prove that it is running. The gateway finds out
only when it asks a question. So right after you quit Ollama, it still says `CLOSED`.

## DELETE /v1/cache: clear the cache

Removes every saved answer. The next question goes to a model.

```json
{ "clearedAnswers": 3 }
```

Usage totals are not affected. Restarting the gateway also empties the cache.

## Health check and API description

- **`GET /actuator/health`** returns `{"status":"UP"}` when the gateway is running. Monitoring tools use it. It does not
  say whether Ollama or Gemini is available.
- **`GET /v3/api-docs`** returns the description of all APIs in the OpenAPI format. Swagger is built from it, and other
  tools can create client code from it.

## Errors

Errors have the same form every time, with a `status`, a `title` and a `detail`.

| Status | Meaning | What to do |
|---|---|---|
| **400** | The request is wrong, or the model rejected it | Read `detail`. It says what is wrong |
| **405** | The wrong HTTP method, for example opening `/v1/chat` in a browser | Use `POST` |
| **503** | No provider could answer | Read `providers`. It gives the reason for each one |

An example of a 503:

```json
{
  "title": "Service Unavailable",
  "status": 503,
  "detail": "No AI provider could answer",
  "providers": {
    "ollama": "Ollama is not running or timed out",
    "gemini": "Skipped because allowCloud is false"
  }
}
```

If it is known when it makes sense to try again, the response has a `Retry-After` header with the number of seconds.

**A 400 does not switch to the next provider**, because the request itself is wrong and another model would reject it too.

---

Next: [Code guide](code-guide.md)
