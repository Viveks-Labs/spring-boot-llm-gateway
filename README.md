# Spring Boot LLM Gateway

[![CI](https://github.com/Viveks-Labs/spring-boot-llm-gateway/actions/workflows/ci.yml/badge.svg)](https://github.com/Viveks-Labs/spring-boot-llm-gateway/actions/workflows/ci.yml)
[![License: Apache 2.0](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE.md)
[![Java 17 or newer](https://img.shields.io/badge/Java-17%2B-orange?logo=openjdk&logoColor=white)](docs/setup-local.md)
[![Spring Boot 4.2.1](https://img.shields.io/badge/Spring%20Boot-4.2.1-6DB33F?logo=springboot&logoColor=white)](pom.xml)
[![OpenAPI 3.1](https://img.shields.io/badge/OpenAPI-3.1-6BA539?logo=openapiinitiative&logoColor=white)](docs/api-guide.md)

**A simple reference project that shows how to build an LLM gateway with Java and Spring Boot: one API in front of many
AI models, so you can switch or add a model without changing your applications.**

Download it, run it on your own computer for free, stop one AI model and watch the next one take over, then use it as a
starting point for your own gateway.

By [Vivek's Labs](https://vivek.id). Free to use under the [Apache License 2.0](LICENSE.md).

![The chat page: Ollama answers the first question, then Gemini takes over](docs/images/chat-fallback.png)

*Ollama answered the first question. Then it was stopped, and Gemini answered the next one. The page did not change, and
neither did any code.*

## Contents

- [What is an LLM gateway?](#what-is-an-llm-gateway)
- [The problem it solves](#the-problem-it-solves)
- [What this project does](#what-this-project-does)
- [Why Ollama and Gemini?](#why-ollama-and-gemini)
- [How it works](#how-it-works)
- [Quick start](#quick-start)
- [Two pages for testing](#two-pages-for-testing)
- [The APIs](#the-apis)
- [Switch or add a model](#switch-or-add-a-model)
- [Business use case](#business-use-case)
- [The libraries used](#the-libraries-used)
- [Guides](#guides)
- [Security and privacy](#security-and-privacy)
- [Known limits](#known-limits)
- [License and contributing](#license-and-contributing)

## What is an LLM gateway?

An **LLM** (large language model) is the kind of AI that answers questions in plain language, such as Gemini, Claude or
the models behind ChatGPT.

An **LLM gateway** is a program that sits between your applications and those models. Your applications send every
question to the gateway. The gateway decides which model answers, and sends the answer back.

Think of it as a hotel reception desk. Guests ask at the desk. They don't need to know which member of staff will help
them, or who is on holiday today.

## The problem it solves

Every AI service has its own web address, its own login and its own format. If an application calls one directly, it is
tied to that service. That hurts when:

- **the price goes up**, and you want to move to a cheaper model
- **a model is retired**, and everything that uses it stops working
- **a better model appears**, and you want to try it
- **the service is down or your limit is used up**, and users get errors

With ten applications, each of these means changing, testing and releasing ten applications.

**With a gateway, you change one settings file.** The applications keep calling the same API and never notice.

## What this project does

It is a working example that you can run and learn from. It shows how to:

- **Switch automatically:** if the first model can't answer, the next one does.
- **Add a model without code:** most AI services need only a few lines in a settings file.
- **Save answers (caching):** a repeated question is answered at once, without asking a model.
- **Skip a failing model:** after three failures in a row, it is left alone for 15 seconds, so users don't wait for it.
- **Track tokens and cost:** each request is recorded, with what it cost and what it would cost at normal prices.
- **Keep private questions private:** one setting makes sure that a question never leaves your computer.
- **Test everything in a browser:** a chat page and a Swagger page are built in.

## Why Ollama and Gemini?

**Because both are free, so anyone can run this project without paying.** They are also very different, which makes them
a good test of switching.

| | Ollama | Gemini |
|---|---|---|
| What it is | A program that runs AI models on your own computer | Google's AI model, used over the internet |
| Cost | Free | Free within daily limits, no billing needed |
| Needs internet | No, only for the first download | Yes |
| Needs a key | No | Yes, a free one |
| Privacy | Your questions stay on your computer | Google may use free-plan questions to improve its products |
| Role here | Goes first | Takes over when Ollama can't answer |

These are only the starting point. You can [switch or add a model](#switch-or-add-a-model) at any time.

## How it works

```
 Your application, the chat page or Swagger
        |
        |  POST /v1/chat
        v
 +---------------------- LLM Gateway ----------------------+
 |                                                         |
 |  1. Cache        Was this asked in the last hour?       |
 |        |         Yes: return the saved answer           |
 |        v  No                                            |
 |  2. Router       Ask the first model in the list.       |
 |        |         If it can't answer, ask the next one   |
 |        v                                                |
 |  3. Usage        Record the tokens and the cost         |
 |                                                         |
 +--------|--------------------|-------------------|-------+
          v                    v                   v
       Ollama               Gemini         any service you add
   (this computer)         (online)
```

The answer always has the same format, whichever model wrote it. It also says who answered, why, and what it cost.

## Quick start

**These steps are written for Windows 11, where the project was built and tested.** It also runs on Mac and Linux: only
a few commands differ. The guides have notes for each system.

You need **JDK 17 or newer** and about **4 GB of free disk space** for the AI model.

Type the commands in **PowerShell**: press the Windows key, type `PowerShell` and press Enter.

**1. Install Ollama and download a model**

Download it from [ollama.com/download](https://ollama.com/download) and run the installer. The
[Ollama guide](docs/setup-ollama.md) shows each click. Then open a **new** PowerShell window:

```powershell
ollama pull qwen3.5:4b
```

**2. Get a free Gemini key**

Go to [aistudio.google.com/apikey](https://aistudio.google.com/apikey), sign in with a Google account and create a key.
Save it as an environment variable called `GEMINI_API_KEY`, then open a **new** PowerShell window. The
[Gemini guide](docs/setup-gemini.md) shows each click.

You can skip this step. The gateway then works with Ollama only.

**3. Get the code**

```powershell
git clone https://github.com/Viveks-Labs/spring-boot-llm-gateway.git
cd spring-boot-llm-gateway
```

**4. Start it**

```powershell
.\mvnw.cmd spring-boot:run
```

The first start downloads the libraries. Wait for `Started LlmGatewayApplication`.

**5. Try it**

Open **http://127.0.0.1:8080** and ask a question. Then right-click the Ollama icon near the clock, choose **Quit
Ollama**, and ask another question. This time Gemini answers.

Something not working? See [Troubleshooting](docs/troubleshooting.md).

## Two pages for testing

**The chat page: http://127.0.0.1:8080**

For seeing the gateway in action. Under each answer it shows which model wrote it, which ones failed first, and how long
it took. It also has two switches: **Keep on this PC** and **Skip cache**.

**Swagger: http://127.0.0.1:8080/swagger-ui.html**

For testing the APIs one by one. It has ready-made examples, and explains what you should see for each one. The link
**Test all APIs here** on the chat page opens it.

[Test on your computer](docs/test-local.md) has a step-by-step tour of both.

## The APIs

| API | What it does |
|---|---|
| `POST /v1/chat` | Asks a question |
| `GET /v1/usage` | Shows requests, tokens, cost and how often the cache helped |
| `GET /v1/providers` | Shows whether each model is in use or paused |
| `DELETE /v1/cache` | Removes every saved answer |
| `GET /actuator/health` | Says whether the gateway is running |

A question needs only `messages`. Two optional flags control how it is answered:

```json
{
  "messages": [
    { "role": "user", "content": "Explain DNS in one sentence" }
  ],
  "allowCloud": false,
  "noCache": true
}
```

- **`allowCloud: false`** keeps the question on this computer. It is never sent to an online model, even if that means
  no answer.
- **`noCache: true`** ignores saved answers and asks a model again.

The [API guide](docs/api-guide.md) explains every field, every error and when to use each flag.

## Switch or add a model

Everything is in one file: `src/main/resources/application.yml`.

**Change the order.** The first one is asked first:

```yaml
gateway:
  provider-order: [gemini, ollama]
```

**Change the model:**

```yaml
  ollama:
    model: qwen3.5:2b
```

**Add another AI service, with no code.** The file already has commented blocks for OpenRouter, Groq, Mistral, Cerebras,
OpenAI, Claude, DeepSeek, Azure OpenAI, Amazon Bedrock, LM Studio and vLLM. Uncomment one, add its name to
`provider-order` and restart:

```yaml
gateway:
  provider-order: [ollama, gemini, groq]

  openai-compatible:
    - name: groq
      base-url: https://api.groq.com/openai/v1
      model: openai/gpt-oss-20b
      api-key: ${GROQ_API_KEY:}
      cloud: true
      billing-enabled: false
```

[Switch or add a model](docs/add-a-model.md) shows each step, and what to do for a service with a completely different
format.

## Business use case

A software company uses AI in ten products. A model's price doubles. Without a gateway, moving to a cheaper model means
ten projects, so the company keeps paying. With a gateway, it is one setting.

The [business use case](docs/business-use-case.md) works through this with real prices, and lists what to add before
using a gateway in a company.

## The libraries used

| Library | What it does here |
|---|---|
| **Spring Boot 4.2** | The framework. Starts the app and connects its parts |
| **Spring Web MVC** | The web server and the APIs. Also serves the chat page |
| **Spring RestClient** | Calls Ollama, Gemini and other AI services over HTTP |
| **Spring Validation** | Checks each request, for example that `messages` is not empty |
| **Spring Data JPA** and **H2** | Save tokens and cost in a small database that runs inside the app |
| **Spring Boot Actuator** | Provides the health check |
| **Caffeine** | The cache: keeps recent answers in memory, with a time limit and a size limit |
| **Resilience4j** | The circuit breaker: stops calling a model for a while after repeated failures |
| **springdoc-openapi** | Creates the Swagger page from the code |
| **JUnit** and **WireMock** | Run the tests against fake AI servers, so they need no key and use no quota |

All are free and open source. Maven downloads them for you. The [Code guide](docs/code-guide.md) shows where each one is
used.

## Guides

Read them in this order if you are new:

1. [Set up your computer](docs/setup-local.md): Java, the code, Eclipse.
2. [Set up Ollama](docs/setup-ollama.md): install it, choose a model, start and stop it.
3. [Get a Gemini key](docs/setup-gemini.md): create a free key and save it safely.
4. [Test on your computer](docs/test-local.md): automated tests, the chat page and Swagger.
5. [API guide](docs/api-guide.md): every API, flag, field and error.
6. [Code guide](docs/code-guide.md): what each class does, and how a question travels through the code.
7. [Switch or add a model](docs/add-a-model.md): change the model, or add a new AI service.
8. [Business use case](docs/business-use-case.md): a real problem that a gateway solves.

Whenever you get stuck: [Troubleshooting](docs/troubleshooting.md).

## Security and privacy

- **Private questions stay on your computer** with `allowCloud: false`, or **Keep on this PC** on the chat page.
- **Questions and answers are never saved in the database**, only token counts and costs. Saved answers are kept in
  memory for one hour.
- **Free online plans may use your questions** to improve their products. Don't send them private information.
- **Keys are read from environment variables.** Never write one in a file that goes to Git.
- **Only your own computer can connect.** The gateway has no login, so keep it that way unless you add one.

See the [Security Policy](SECURITY.md) for more.

## Known limits

- Answers arrive all at once, not word by word.
- It handles text only, not images or files.
- The cache is in memory. It is empty after a restart, and it is not shared between several copies of the gateway.
- Small local models can be wrong or slow. Check anything important.
- This is a learning project. The [business use case](docs/business-use-case.md#what-to-add-for-a-real-company) lists
  what a company would need to add.

## License and contributing

This project is open source under the [Apache License 2.0](LICENSE.md). You may use, change and share it, including
in commercial work. If you share it, include the license and the [NOTICE](NOTICE) file, and say which files you changed.

The Maven wrapper scripts (`mvnw` and `mvnw.cmd`) come from the Apache Software Foundation, under the same license.
AI models and services have their own terms.

Ideas and fixes are welcome. See [Contributing](CONTRIBUTING.md).

Copyright (c) 2026 [Vivek's Labs](https://vivek.id)
