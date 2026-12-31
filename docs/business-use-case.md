# Business use case

This page describes a real business problem and how an LLM gateway solves it.

[Back to the main page](../README.md) | Previous: [Switch or add a model](add-a-model.md)

## Summary

- AI prices and models change every few months.
- An application that calls one AI service directly is tied to it.
- With a gateway in between, moving to another model is one setting instead of one project per application.

## Example: a software company with AI in ten products

**Company:** it sells business software. Ten of its products use AI, to summarize support tickets, write product
descriptions and answer help questions. Together they send 10 million requests a month.

**Problem:** each product was written for one AI service. To change the service or the model, ten teams must change, test
and release their product. So the company stays where it is, even when that is expensive.

**Solution:** all ten products call the gateway. The model is chosen there, in one place.

**Who benefits:**

- **Management** can react to prices, and has a better position when it negotiates with a supplier.
- **Developers** write against one API, and don't have to learn each AI service.
- **Users** get answers even when one service has a problem.

## Four reasons to switch

### 1. The price goes up

This is a real example. Google announced that Gemini 3.8 Flash costs twice as much from 1 January 2027. For 10 million
requests a month, with 1,500 input tokens and 300 output tokens each:

| Choice | Price per 1 million tokens | Cost per month |
|---|---|---|
| Gemini 3.8 Flash until 31 December 2026 | $0.75 input, $3.75 output | $22,500 |
| Gemini 3.8 Flash from 1 January 2027 | $1.50 input, $7.50 output | **$45,000** |
| Gemini 3.5 Flash-Lite | $0.30 input, $2.50 output | **$12,000** |

*Prices from [Google's price list](https://ai.google.dev/gemini-api/docs/pricing), checked on 30 December 2026. They
change, so check them again.*

If the smaller model is good enough for the task, switching saves $33,000 a month. With the gateway, that is one line:

```yaml
    model: gemini-3.5-flash-lite
```

### 2. A model is retired

AI services switch off old models. Gemini 2.0 Flash was shut down on 1 June 2026, for example. Every product that called
it directly had to be changed before that date. With a gateway, only the gateway changes.

### 3. A better model appears

New models come out all the time. The company can try one within a day, compare the answers and the cost, and go back if
it is not better.

### 4. The service has a problem

A service can be down, slow or over its limit. The gateway moves to the next one by itself, and the products don't notice.

## How a switch works

1. The company adds the new service to `application.yml`, but leaves it out of `provider-order`. Nothing changes yet.
2. It tests the new model with real questions on a test copy of the gateway.
3. It changes `provider-order` and restarts the gateway.
4. All ten products now use the new model. None of them was changed.
5. `GET /v1/usage` shows the new cost.
6. If there is a problem, the company changes the order back.

See [Switch or add a model](add-a-model.md) for the details.

## Extra benefits

- **One place for cost.** The gateway records tokens and cost for every request.
- **Less to pay for.** Repeated questions are answered from the cache.
- **One place for the privacy rule.** Questions marked as private go only to models that the company runs itself.

## Check before a real rollout

- **A cheaper model may give weaker answers.** Test it with your own questions first. The gateway makes switching easy, but
  it can't make two models equally good.
- **Each service has its own rules** about data and privacy. Get approval before you add one. Free plans are usually not
  suitable for company data.
- **The gateway becomes important.** If it stops, all products lose their AI. Run more than one copy.

**When is a gateway not worth it?** For one small application with one model, calling the service directly is simpler.

## What this project already has

- one API for all models
- automatic switching, with a circuit breaker
- new services through settings, without code
- a cache
- token and cost tracking
- a rule that keeps private questions on your own systems

## What to add for a real company

- **Login:** a key for each product or team, and HTTPS
- **Cost per team**, and a spending limit
- **A shared cache and database**, such as Redis and PostgreSQL, so that several copies of the gateway can work together
- **Answers that arrive word by word** (streaming)
- **A model for each task:** a cheap one for simple tasks and a strong one for difficult ones
- **Monitoring and alerts**
- **A server for local models.** Ollama on one computer is fine for learning, but not for many users

---

[Back to the main page](../README.md)
