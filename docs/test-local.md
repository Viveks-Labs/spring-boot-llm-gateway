# Test on your computer

This page starts the gateway and tests everything it does, step by step.

[Back to the main page](../README.md) | Previous: [Get a Gemini key](setup-gemini.md) | Next: [API guide](api-guide.md)

There are four things to try:

1. Run the automated tests.
2. Start the gateway.
3. Use the chat page, and watch one model take over from another.
4. Use Swagger to test each API.

## 1. Run the automated tests

In Eclipse, right-click the project and choose **Run As > Maven test**.

Or in PowerShell, inside the project folder:

```powershell
.\mvnw.cmd test
```

You should see:

```
Tests run: 30, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

The tests use fake AI servers on your own computer. So they need no Ollama and no key, and use none of your free
requests. Messages such as `WARN ... ollama unavailable` are normal: the tests break the fake servers on purpose.

**What they check:**

- **`GatewayFlowTest`:** the switch from Ollama to Gemini, the cache, the privacy rule, the circuit breaker and the cost.
- **`OpenAiCompatibleTest`:** AI services that are added only in the settings file.
- **`LlmGatewayApplicationTests`:** the whole app, with its database, chat page, Swagger and health check.

## 2. Start the gateway

1. Start Ollama.
2. In Eclipse, open `src/main/java/com/vlabs/llmgateway/LlmGatewayApplication.java`.
3. Right-click it and choose **Run As > Java Application**.
4. Wait for these lines in the Console:

   ```
   Providers in use, in order: [ollama, gemini]
   Started LlmGatewayApplication
   ```

Or in PowerShell: `.\mvnw.cmd spring-boot:run`

**To stop it**, click the red square in the Eclipse Console, or press **Ctrl + C** in PowerShell. Run only one copy at a
time, because two can't share the same port and database.

## 3. The chat page

Open **http://127.0.0.1:8080**.

![The chat page](images/chat-home.png)

**What is on the page:**

| Part | What it does |
|---|---|
| **Test all APIs here** | Opens Swagger in a new tab |
| **How it works** | Explains the page |
| The three questions | Click one to try it at once |
| **Keep on this PC** | Sends `allowCloud: false`. Your question never goes to an online model |
| **Skip cache** | Sends `noCache: true`. Always asks a model again |
| **New chat** | Clears the conversation. It appears after your first question |

**The line under each answer** shows how the gateway got it:

- a **green dot** means that a model on this computer answered
- a **blue dot** means that an online model answered
- a **red cross** means that this model was tried first and could not answer
- an **orange dot** means that it is a saved answer, and no model was asked

### Try these five things

**1. A normal question.** Ask "What is the capital of France?". You should see a green **Ollama**. The first answer can
take a minute, because the model has to load.

**2. The switch.** Right-click the Ollama icon near the clock and choose **Quit Ollama**. Now ask "And of Japan?". You
should see a red cross for Ollama and a blue **Gemini**, with the reason:

![Gemini takes over when Ollama is stopped](images/chat-fallback.png)

This also shows that the chat remembers your earlier question.

**3. A private question.** With Ollama still stopped, turn on **Keep on this PC** and ask something else. You get a clear
message that no model on this computer can answer, and that the question was not sent online.

**4. Back to normal.** Start Ollama, wait 15 seconds and click **Try again**. Ollama answers.

**5. The cache.** Turn off **Keep on this PC**, click **New chat** and ask about France again. You should see an orange
**Saved answer**, almost at once. Turn on **Skip cache** and ask once more in a new chat: a model answers this time.

### How the chat remembers

The gateway itself does not remember anything between questions. The page keeps the conversation in your browser, and
sends the last nine questions and answers along with each new one. They stay there until you click **New chat**.

If you turn **Keep on this PC** off, the questions that you asked while it was on are left out of what is sent.

## 4. Swagger

Click **Test all APIs here**, or open **http://127.0.0.1:8080/swagger-ui.html**.

![Swagger with the four APIs](images/swagger-overview.png)

Swagger is a web page that lists every API and lets you call it. It is made automatically from the code, so it is always
up to date.

**To ask a question:**

1. Click **POST /v1/chat**.
2. Choose one of the three **Examples**.
3. Read the explanation below it. It says what you should see in each situation.
4. Click **Execute**, and scroll down to the response.

![The three examples, with the expected results](images/swagger-examples.png)

### A complete test

Do these in order. Each one tests a different part of the gateway.

| # | Do this | You should see |
|---|---|---|
| 1 | Ollama running. Run **Ask Question - Skip Cache** | `"provider": "ollama"`, `"cached": false` |
| 2 | Run **Ask Question - With Cache** | `"cached": true`, because step 1 saved the answer |
| 3 | Run **DELETE /v1/cache** | `"clearedAnswers": 1` or more |
| 4 | Run **Ask Question - With Cache** again | `"cached": false`. A model answered |
| 5 | Quit Ollama. Run **Ask Question - Skip Cache** | `"provider": "gemini"`, `"fallback": true` |
| 6 | Run **Ask Question - Ollama no Gemini** | HTTP **503**. The question was not sent to Google |
| 7 | Run **Ask Question - Skip Cache** again, then **GET /v1/providers** | `"ollama": "OPEN"`. It is paused after 3 failures |
| 8 | Start Ollama, wait 15 seconds, run **Ask Question - Skip Cache** | `"provider": "ollama"` again |
| 9 | Run **GET /v1/usage** | The totals of everything you did, with the cost |

The [API guide](api-guide.md) explains each field.

## 5. Test from the command line (optional)

**Windows PowerShell:**

```powershell
$body = @{
  messages = @(@{ role = "user"; content = "Explain DNS in one sentence" })
  noCache = $true
} | ConvertTo-Json -Depth 5

Invoke-RestMethod http://127.0.0.1:8080/v1/chat -Method Post -ContentType "application/json" -Body $body
```

**Mac and Linux:**

```
curl http://127.0.0.1:8080/v1/chat -H "Content-Type: application/json" \
  -d '{"messages":[{"role":"user","content":"Explain DNS in one sentence"}],"noCache":true}'
```

---

Next: [API guide](api-guide.md)
