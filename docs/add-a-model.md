# Switch or add a model

The gateway is made to be changed. This page shows where, and how.

[Back to the main page](../README.md) | Previous: [Code guide](code-guide.md) | Next:
[Business use case](business-use-case.md)

| What you want | Where to change it | Code needed? |
|---|---|---|
| Ask the models in a different order | `provider-order` | No |
| Stop using a model | `provider-order` | No |
| Use a different Ollama or Gemini model | `model` | No |
| Add a service that uses OpenAI's format | `openai-compatible` | No |
| Add a service with its own format | A new class that implements `AiProvider` | Yes |

All settings are in `src/main/resources/application.yml`. Restart the gateway after each change.

**The applications that use the gateway never change.** They keep calling the same API.

## Change the order

The first one is asked first. The others are used only when those before them can't answer.

```yaml
gateway:
  provider-order: [gemini, ollama]
```

**This list is also the on/off switch.** A provider that is not in it is never used:

```yaml
gateway:
  provider-order: [gemini]        # Gemini only
```

## Use a different model

**Ollama:** download it, then change the name.

```powershell
ollama pull qwen3.5:2b
```

```yaml
  ollama:
    model: qwen3.5:2b
```

**Gemini:** change the name, and add its price under `pricing` so that the cost is right.

```yaml
  gemini:
    model: gemini-3.8-flash
```

## Add an AI service without code

Many AI services accept the same format as OpenAI. The gateway can use all of them.

**Ready-made blocks** are in `application.yml`, commented out:

- **With a free plan:** OpenRouter, Groq, Mistral, Cerebras
- **Usually paid:** OpenAI, Anthropic Claude, DeepSeek, Azure OpenAI, Amazon Bedrock
- **On your own computer, free:** LM Studio, vLLM

Free plans change often, so check the service's own page. Other services that use OpenAI's format should work too.

### Example: OpenRouter

OpenRouter is a good first choice. One free key gives you many models, and `openrouter/free` picks a free one for you.

1. **Create a key** at [openrouter.ai/settings/keys](https://openrouter.ai/settings/keys).
2. **Save it** as an environment variable called `OPENROUTER_API_KEY`, in the same way as the
   [Gemini key](setup-gemini.md#2-save-the-key-on-windows). Then close and reopen Eclipse.
3. **Uncomment the block** in `application.yml`. Remove the `# ` in front of `openai-compatible:` and of the OpenRouter
   lines, but keep the spaces before it. It should look like this:

   ```yaml
     openai-compatible:
       - name: openrouter
         base-url: https://openrouter.ai/api/v1
         model: openrouter/free
         api-key: ${OPENROUTER_API_KEY:}
         cloud: true
         billing-enabled: false
   ```

4. **Add its name** to the list:

   ```yaml
   gateway:
     provider-order: [ollama, gemini, openrouter]
   ```

5. **Restart.** The Console should say `Providers in use, in order: [ollama, gemini, openrouter]`.

To see it answer without stopping the others, put it first for a moment: `[openrouter, ollama, gemini]`.

**To turn it off**, remove its name from `provider-order`. Its block can stay in the file. It is never called then, and
needs no key.

### The settings of a service

| Setting | Required | Meaning |
|---|---|---|
| `name` | Yes | Your own name for it. Used in `provider-order`, and must be unique |
| `base-url` | Yes | The address before `/chat/completions` |
| `model` | Yes | The model's name, exactly as the service writes it |
| `api-key` | For online services | Always `${SOME_VARIABLE:}`, never the key itself |
| `cloud` | Yes | `true` for an online service, `false` if it runs on this computer |
| `billing-enabled` | No | `true` if you pay for it. Then also add the model to `pricing` |
| `max-tokens-field` | No | Newer OpenAI models need `max_completion_tokens` |
| `connect-timeout`, `read-timeout` | No | How long to wait. 5 and 60 seconds if left out |

### The cloud setting protects private questions

A question with `allowCloud: false` goes only to providers with `cloud: false`.

**Never set `cloud: false` for an online service.** Private questions would be sent to it. This setting has no default
value, so the app does not start if you forget it.

### Paid services

Set `billing-enabled: true` and add the price. The app does not start without it, because the cost would be recorded as 0.
This example uses invented prices:

```yaml
  pricing:
    - model: name-of-the-model
      effective-from: "2027-01-01"
      input-per-million: 1.00
      output-per-million: 5.00
```

The gateway records the cost, but it does not stop you from spending. Set a spending limit at the service itself.

## Add a service with its own format

If a service does not accept OpenAI's format, write one class. Use `GeminiProvider` as an example, because Gemini has its
own format too.

**1. Create the class** in the `provider` folder:

```java
@Component
public class MyProvider implements AiProvider {

    @Override
    public String name() {
        return "my-service";
    }

    @Override
    public String model() {
        return "their-model";
    }

    @Override
    public boolean cloud() {
        return true;
    }

    @Override
    public boolean billed() {
        return false;
    }

    @Override
    public AiResponse chat(AiRequest request) {
        // 1. Turn the request into the JSON that the service expects.
        // 2. Send it with a RestClient. GatewayConfig.httpClient creates one with timeouts.
        // 3. Turn the reply into an AiResponse.
        // If the service can't answer now, throw ProviderUnavailableException: the next one is tried.
        // If the request itself is wrong, throw ProviderRejectedException: the user is told.
        throw new ProviderUnavailableException("my-service is not finished yet", null);
    }

}
```

**2. Add its name** to `provider-order`:

```yaml
gateway:
  provider-order: [ollama, gemini, my-service]
```

**3. Add its settings** to `GatewayProperties` and `application.yml`, instead of writing them in the class.

**4. Write a test**, like the ones in `GatewayFlowTest`.

That is all. The router, the cache, the circuit breaker, the cost tracking, the APIs and the chat page work with it
at once, because they know only the `AiProvider` interface.

## Before you switch in a real project

A different model gives different answers. A cheaper one may be good enough, or it may not.

1. Collect 20 to 50 real questions with answers that you are happy with.
2. Ask the new model the same questions, with `noCache: true`.
3. Compare the answers, the time and the cost.
4. Then change the order.

---

Next: [Business use case](business-use-case.md)
