# Get a Gemini key

Gemini is Google's AI model. In this project it takes over when Ollama can't answer. You need a free key to use it.

[Back to the main page](../README.md) | Previous: [Set up Ollama](setup-ollama.md) | Next:
[Test on your computer](test-local.md)

You can skip this page. The gateway then works with Ollama only, and tells you that `GEMINI_API_KEY is not set` when
Ollama is stopped.

## 1. Create the key

1. Open [aistudio.google.com/apikey](https://aistudio.google.com/apikey). This is Google AI Studio, a different site from
   the Gemini chat app.
2. Sign in with your Google account and accept the terms. A personal account is the easiest, because a company or school
   may block this page.
3. If there is no key in the list yet, click **Create API key** and choose the default project.
4. Copy the key.

**Skip anything about billing.** You don't need it. Without billing, going over the free limit gives you an error, never
a bill.

## 2. Save the key on Windows

An environment variable keeps the key out of the code, so it can't end up on GitHub by accident.

1. Press the Windows key, type **Edit environment variables for your account**, and open it.
2. Under **User variables**, click **New**.
3. For the name, enter `GEMINI_API_KEY`. For the value, paste your key.
4. Click **OK** in both windows.
5. **Close and reopen PowerShell and Eclipse.** Programs that are already open don't see the new variable. In Eclipse,
   use **File > Exit**, because **File > Restart** may keep the old settings.

Check it in a new PowerShell window. This does not show the key itself:

```powershell
if ($env:GEMINI_API_KEY) { "Key is set" } else { "Key is missing" }
```

## 3. Test the key

```powershell
$body = @{ contents = @(@{ parts = @(@{ text = "Say hello in one sentence" }) }) } | ConvertTo-Json -Depth 6

$r = Invoke-RestMethod "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent" `
  -Method Post -ContentType "application/json" `
  -Headers @{ "x-goog-api-key" = $env:GEMINI_API_KEY } -Body $body

$r.candidates[0].content.parts[0].text
$r.usageMetadata
```

You should see a greeting and the number of tokens. If you get a 401 error, wait a minute: a new key can take a moment to
start working.

## 4. How the gateway uses it

This is already in `src/main/resources/application.yml`, so there is nothing to change:

```yaml
gateway:
  gemini:
    model: gemini-3.5-flash-lite
    api-key: ${GEMINI_API_KEY:}
```

`${GEMINI_API_KEY:}` means "read the environment variable". **Never write the key itself here.**

**Why `gemini-3.5-flash-lite`?** It is fast, and the free plan allows many more requests per day for the "Lite" models
than for the larger ones. To see your own limits, open [aistudio.google.com/rate-limit](https://aistudio.google.com/rate-limit).

## Good to know

- **The free plan has limits** per minute and per day. When you reach one, the gateway says `Gemini free-tier limit
  reached`, and tries the next model if there is one. The daily limit starts again at midnight Pacific time.
- **Google may use free-plan questions to improve its products.** Don't send private information. Use
  **Keep on this PC** on the chat page, or `allowCloud: false`, for anything private.
- **If your key leaks**, create a new one on the same page and delete the old one.

## Mac and Linux

Creating the key is the same. To save it, add this line to `~/.zshrc` on a Mac, or `~/.bashrc` on most Linux systems:

```
export GEMINI_API_KEY="your-key"
```

Then open a new terminal, and start the gateway or Eclipse from it. To check the key:

```
[ -n "$GEMINI_API_KEY" ] && echo "Key is set" || echo "Key is missing"
```

---

Next: [Test on your computer](test-local.md)
