# Set up Ollama

Ollama is a free program that runs AI models on your own computer. In this project it goes first: it answers every
question, unless it is stopped.

[Back to the main page](../README.md) | Previous: [Set up your computer](setup-local.md) | Next:
[Get a Gemini key](setup-gemini.md)

- [Install it on Windows](#1-install-it-on-windows)
- [Choose and download a model](#2-choose-and-download-a-model)
- [Test it](#3-test-it)
- [Start and stop it](#4-start-and-stop-it)
- [The address and port](#5-the-address-and-port)
- [Mac and Linux](#mac-and-linux)

## 1. Install it on Windows

1. Open [ollama.com/download](https://ollama.com/download) and download the Windows version.
2. Run `OllamaSetup.exe` and click **Install**. You don't need administrator rights.
3. Ollama starts by itself. Its icon appears near the clock. Click the **^** arrow if it is hidden.
4. Open a **new** PowerShell window and check it:

   ```powershell
   ollama --version
   ```

**If PowerShell says that `ollama` is not recognized**, the window was open before the installation. Close it, open a new
one and try again. If that doesn't help, see [Troubleshooting](troubleshooting.md#ollama).

## 2. Choose and download a model

Ollama comes without a model. It is like a music player without any songs, so you need to download one:

```powershell
ollama pull qwen3.5:4b
```

This is about 3.4 GB. Check that it is there:

```powershell
ollama list
```

**Why `qwen3.5:4b`?**

- It is free and open source.
- It is small enough for a normal computer, and needs no special graphics card.
- It is good enough for questions, summaries and short pieces of code.

"4b" means 4 billion parameters, which is a measure of the model's size. Bigger models give better answers but need more
memory and are slower.

**Which one should you use?**

| Your memory (RAM) | Model | Notes |
|---|---|---|
| 8 GB or less | `qwen3.5:2b` | Smaller and faster, simpler answers |
| 16 GB or more | `qwen3.5:4b` | The default in this project |
| Any, for a quick test | `qwen3.5:0.8b` | Very small. Enough to test the gateway, but weak answers |

If you choose a different one, change it in `src/main/resources/application.yml` too:

```yaml
gateway:
  ollama:
    model: qwen3.5:2b
```

The name must be exactly the same as in `ollama list`. You can find more models at
[ollama.com/library](https://ollama.com/library).

## 3. Test it

**Chat with it:**

```powershell
ollama run qwen3.5:4b
```

Type a question and press Enter. Type `/bye` to leave. The first answer is slow, because the model has to load.

**Test the API that the gateway uses:**

```powershell
$body = @{
  model = "qwen3.5:4b"; stream = $false; think = $false
  messages = @(@{ role = "user"; content = "Say hello in one sentence" })
} | ConvertTo-Json -Depth 5

$r = Invoke-RestMethod http://127.0.0.1:11434/api/chat -Method Post -ContentType "application/json" -Body $body
$r.message.content
$r | Select-Object prompt_eval_count, eval_count
```

You should see a greeting and two numbers. `prompt_eval_count` is the number of tokens in your question, and `eval_count`
is the number in the answer. The gateway uses them to work out the cost.

## 4. Start and stop it

You need this to test the switch to Gemini.

| | How |
|---|---|
| **Start** | Press the Windows key, type `Ollama` and press Enter |
| **Stop** | Right-click the Ollama icon near the clock and choose **Quit Ollama** |
| **Is it running?** | Open http://127.0.0.1:11434 in a browser. It says `Ollama is running` |

The same with PowerShell:

```powershell
# Is it running?
try { Invoke-RestMethod http://127.0.0.1:11434 -TimeoutSec 3 } catch { "Ollama is NOT running" }

# Stop it
Get-Process "ollama*" | Stop-Process -Force

# Start it
Start-Process "$env:LOCALAPPDATA\Programs\Ollama\ollama app.exe"
```

**Three common mistakes:**

- **Closing the chat window does not stop Ollama.** It keeps running in the background.
- **`ollama stop qwen3.5:4b` does not stop Ollama either.** It only removes the model from memory. The next question loads
  it again.
- **`ollama list` and `ollama ps` can start Ollama again** on Windows. Use the first command above to check.

## 5. The address and port

Ollama always listens on this address, unless you change it:

```yaml
gateway:
  ollama:
    base-url: http://127.0.0.1:11434
```

- `127.0.0.1` means "this computer".
- `11434` is Ollama's own default port. You don't set it anywhere in Ollama.

**To use another port**, change it in both places:

1. Add an environment variable `OLLAMA_HOST` with the value `127.0.0.1:11500`, then quit Ollama and start it again.
2. Change `base-url` in `application.yml` to `http://127.0.0.1:11500`, and restart the gateway.

Don't set `OLLAMA_HOST` to `0.0.0.0` unless other computers need to use it. Ollama has no password.

## Mac and Linux

| Step | Mac | Linux |
|---|---|---|
| Install | Download it from [ollama.com/download](https://ollama.com/download) | `curl -fsSL https://ollama.com/install.sh \| sh` |
| Download the model | `ollama pull qwen3.5:4b` | `ollama pull qwen3.5:4b` |
| Start | Open **Ollama** from Applications | `sudo systemctl start ollama` |
| Stop | Click its icon in the menu bar and choose **Quit** | `sudo systemctl stop ollama` |
| Is it running? | `curl http://127.0.0.1:11434` | `curl http://127.0.0.1:11434` |

The address and port are the same on every system.

---

Next: [Get a Gemini key](setup-gemini.md)
