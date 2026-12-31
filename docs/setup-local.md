# Set up your computer

This guide installs Java, gets the code and opens it in Eclipse. The next two guides set up the AI models.

[Back to the main page](../README.md) | Next: [Set up Ollama](setup-ollama.md)

> **This guide is written for Windows 11, where the project was built and tested with JDK 17.** The code itself is plain
> Java and runs on Mac and Linux too. Only paths and some commands differ: see [Mac and Linux](#mac-and-linux).

Type the commands in **PowerShell**: press the Windows key, type `PowerShell` and press Enter. A normal window is
enough. You don't need "Run as administrator".

## 1. What you need

| What | Why | Cost |
|---|---|---|
| Windows 11 | Any edition | |
| JDK 17 or newer | Runs the code | Free |
| 8 GB of memory, 16 GB recommended | The AI model runs in memory | |
| About 4 GB of free disk space | For the AI model | |
| Eclipse, or another Java editor | To read and change the code | Free |
| Git (optional) | To get the code | Free |
| Ollama | Runs an AI model on your computer. [Next guide](setup-ollama.md) | Free |
| A Google account | For a Gemini key. [Guide](setup-gemini.md) | Free |

You do **not** need to install Maven, a database or a web server. The project includes what it needs.

## 2. Check Java

```powershell
java -version
```

The number shown must be 17 or higher.

If it is missing or older, install a JDK, for example Eclipse Temurin from [adoptium.net](https://adoptium.net). Choose
**JDK 17**, **Windows** and **x64**. In the installer, turn on **Set JAVA_HOME variable**. Then open a new PowerShell
window and check again.

## 3. Get the code

With Git:

```powershell
git clone https://github.com/Viveks-Labs/spring-boot-llm-gateway.git
cd spring-boot-llm-gateway
```

Without Git: open the project page on GitHub, click **Code > Download ZIP**, and unzip it.

## 4. Import the project into Eclipse

1. Choose **File > Import > Maven > Existing Maven Projects**.
2. Click **Browse** and select the project folder.
3. Tick `pom.xml` and click **Finish**.
4. Wait while Eclipse downloads the libraries. The first time can take a few minutes.

If you see red errors, right-click the project, choose **Maven > Update Project**, tick **Force Update of
Snapshots/Releases**, and click **OK**.

**Recommended:** go to **Window > Preferences > General > Editors > Text Editors** and tick **Insert spaces for tabs**.
One Tab in `application.yml` stops the app from starting.

## 5. Build it (optional)

This step makes one file that you can run without Eclipse:

```powershell
.\mvnw.cmd clean package
```

At the end you should see:

```
Tests run: 30, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

The finished app is `target\llm-gateway.jar`. Start it with:

```powershell
java -jar target\llm-gateway.jar
```

The tests use fake AI servers, so they pass even before you set up Ollama and Gemini.

## All settings

The settings are in `src/main/resources/application.yml`. The comments there explain each one.

You can also change them without touching the file, by setting an environment variable before the app starts. In
Eclipse, use **Run > Run Configurations > Environment**. Useful ones:

| Environment variable | What it changes | Default |
|---|---|---|
| `GEMINI_API_KEY` | Your Gemini key | none |
| `GATEWAY_PROVIDERORDER` | The order of the models, such as `gemini,ollama` | `ollama,gemini` |
| `GATEWAY_OLLAMA_MODEL` | The Ollama model | `qwen3.5:4b` |
| `GATEWAY_OLLAMA_BASEURL` | Where Ollama is | `http://127.0.0.1:11434` |
| `GATEWAY_ALLOWCLOUDBYDEFAULT` | `false` keeps questions on this computer unless a request says otherwise | `true` |
| `GATEWAY_CACHE_TTL` | How long answers are saved, such as `10m` | `1h` |
| `SERVER_PORT` | The gateway's own port | `8080` |

## Mac and Linux

The steps are the same. These are the differences:

| Windows | Mac and Linux |
|---|---|
| `.\mvnw.cmd` | `./mvnw` |
| `target\llm-gateway.jar` | `target/llm-gateway.jar` |
| PowerShell | Terminal |

Install Java 17:

- **Mac**, with [Homebrew](https://brew.sh): `brew install --cask temurin@17`
- **Ubuntu or Debian:** `sudo apt install openjdk-17-jdk`

If `./mvnw` says `Permission denied`, run `chmod +x mvnw` once.

## Docker (optional)

The project includes a `Dockerfile`. It has not been tested yet, so treat it as a starting point.

```
docker build -t spring-boot-llm-gateway .
docker run --rm -p 127.0.0.1:8080:8080 -e GEMINI_API_KEY spring-boot-llm-gateway
```

Ollama keeps running on your computer, outside Docker. Usage totals are kept only in memory. On Linux, also add
`--add-host=host.docker.internal:host-gateway`, and Ollama must accept connections from the container.

---

Next: [Set up Ollama](setup-ollama.md)
