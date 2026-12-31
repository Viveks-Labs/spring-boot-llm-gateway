# Troubleshooting

Find the message or problem you see, then follow the fix.

[Back to the main page](../README.md)

- [Building the project](#building-the-project)
- [Starting the gateway](#starting-the-gateway)
- [Ollama](#ollama)
- [Gemini](#gemini)
- [Asking questions](#asking-questions)
- [Other AI services](#other-ai-services)

## Building the project

**`found character '\t(TAB)' that cannot start any token`**

There is a Tab character in `application.yml`. YAML files allow only spaces.

1. Open the file in Eclipse and press **Ctrl + F**.
2. Turn on **Regular expressions**.
3. Find `\t` and replace it with two spaces.
4. Check that the lines still line up, then build again.

To prevent it, go to **Window > Preferences > General > Editors > Text Editors** and tick **Insert spaces for tabs**.

**`No compiler is provided in this environment`**

Eclipse is using a JRE, not a JDK. Go to **Window > Preferences > Java > Installed JREs** and add your JDK (17 or newer).

**`release version 17 not supported`**

Java is too old. Check it with `java -version` and install JDK 17 or newer.

**Run As > JUnit Test does nothing or shows an error**

This project uses JUnit 6, which older Eclipse versions can't run. Use **Run As > Maven test**.

**The libraries do not download**

On a company network, Maven often needs proxy settings. Ask your IT team for them.

**Red errors in Eclipse, but Maven works**

Right-click the project and choose **Maven > Update Project**.

## Starting the gateway

**`Port 8080 was already in use`**

Another copy is still running. Click the red square in the Eclipse Console, or press **Ctrl + C** in its PowerShell
window. If another program uses the port, change `server.port` in `application.yml`.

**`Database may be already in use`**

This has the same cause: two copies are running. Stop one.

**`gateway.provider-order contains ..., which is not configured`**

The name is misspelled, or its block under `openai-compatible` is still commented out.

**`cloud is missing`**

Add `cloud: true` for an online service, or `cloud: false` for one on this computer. See
[Switch or add a model](add-a-model.md#the-cloud-setting-protects-private-questions).

**`billing-enabled: true, but gateway.pricing has no price`**

Add the model's price under `pricing`, or set `billing-enabled` to `false` if you don't pay for it.

**The page still shows an old version**

Press **Ctrl + F5**.

## Ollama

**`ollama` is not recognized**

PowerShell was open before Ollama was installed. Close every PowerShell window and open a new one. If you use the terminal
inside Eclipse, restart Eclipse.

If that doesn't help, use the full path:

```powershell
& "$env:LOCALAPPDATA\Programs\Ollama\ollama.exe" list
```

To fix it for good, add this folder to your PATH:

```powershell
$dir = "$env:LOCALAPPDATA\Programs\Ollama"
$userPath = [Environment]::GetEnvironmentVariable("Path", "User")
[Environment]::SetEnvironmentVariable("Path", "$userPath;$dir", "User")
```

**`Ollama is not running or timed out`**

Start Ollama and open http://127.0.0.1:11434 in a browser. It should say `Ollama is running`.

**`Ollama does not have the model ...`**

Download it with the command shown in the message. If you downloaded a different one, change `model` in
`application.yml`. The names must be exactly the same.

**`405 method not allowed` when I open `/api/chat` in a browser**

This is not a problem. It means that Ollama is running. That address accepts only POST requests, and a browser sends GET.

**It is very slow, or there is a memory error**

Close other programs, or use a smaller model such as `qwen3.5:2b`. The first answer is always slower, because the model
has to load.

**I stopped Ollama, but it still answers**

Closing the window is not enough. Right-click its icon near the clock and choose **Quit Ollama**. Also check that the
answer is not a saved one: look for `"cached": true`.

Ollama's own log is `%LOCALAPPDATA%\Ollama\server.log`.

## Gemini

**`GEMINI_API_KEY is not set`**

The gateway can't see the key. Usually Eclipse was open before you saved it.

1. Check that it is saved:

   ```powershell
   if ([Environment]::GetEnvironmentVariable("GEMINI_API_KEY", "User")) { "Saved" } else { "Not saved" }
   ```

2. If it is saved, close Eclipse with **File > Exit** and open it again. Then start the gateway.
3. If it still doesn't work, set it in Eclipse: **Run > Run Configurations > Environment > Add**. On the **Common** tab,
   keep **Local file**, because **Shared file** would write the key into the project folder.

**`Gemini refused the API key`**

Copy the key again, without spaces. A new key can take a minute to start working.

**`Gemini free-tier limit reached`**

Wait a minute. If it was the daily limit, it starts again at midnight Pacific time. See your limits at
[aistudio.google.com/rate-limit](https://aistudio.google.com/rate-limit).

**`Gemini does not have the model ...`**

The model was renamed or retired. Choose a current one from
[Google's list](https://ai.google.dev/gemini-api/docs/models) and change `model` in `application.yml`.

## Asking questions

**I always get the same answer**

It is a saved answer. Turn on **Skip cache**, or send `"noCache": true`.

**It says Gemini, but Ollama is running**

There are two possible reasons:

- It is a saved answer that Gemini wrote earlier. Look for `"cached": true`.
- Ollama failed three times just before, so it is paused for 15 seconds. Wait, then ask again.

**`/v1/providers` says `CLOSED`, but Ollama is stopped**

`CLOSED` means "normal", not "stopped". It changes to `OPEN` after three failed questions. See the
[API guide](api-guide.md#get-v1providers-the-state-of-each-model).

**405 when I open `/v1/chat` in a browser**

A browser sends GET, and this API needs POST. Use the chat page or Swagger.

**A question with "Keep on this PC" gives no answer**

That is what it is for. Ollama is stopped, and the question was not sent online. Start Ollama and click **Try again**.

## Other AI services

**`... refused the API key`**

Check the environment variable's name and value, and restart Eclipse.

**`... could not find the model`**

Copy the model's name exactly from the service's list. Also check `base-url`: it must end before `/chat/completions`.

**`... rejected the request` with a message about `max_tokens`**

Add `max-tokens-field: max_completion_tokens` to the service's block.

**`... needs credit or billing on the account`**

The service wants a payment method, or your credit is used up.

**The answer doesn't come from the new service**

The gateway asks the providers in order, so a new one at the end is used only when the others can't answer. Put it first
to test it.
