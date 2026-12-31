package com.vlabs.llmgateway.provider;

/**
 * One AI service that can answer questions, such as Ollama or Gemini.
 *
 * <p><b>This interface is the main idea of the project.</b> The rest of the code only knows this interface,
 * not the services behind it. That is why a model can be switched or added without changing the router,
 * the cache, the APIs or the applications that call them.
 *
 * <p>Services that accept OpenAI's chat format need no new class: add them to
 * gateway.openai-compatible in application.yml. For any other format, implement this as a
 * Spring component and add its name to gateway.provider-order.
 */
public interface AiProvider {

    /** The name used in gateway.provider-order. */
    String name();

    /** The model it is set to use. */
    String model();

    /** True if prompts leave this PC. Such providers are skipped when allowCloud is false. */
    boolean cloud();

    /** True if this provider charges you for each request. */
    boolean billed();

    /**
     * Asks the question and waits for the answer.
     *
     * @throws ProviderUnavailableException if another provider should be tried
     * @throws ProviderRejectedException if the request itself is the problem
     */
    AiResponse chat(AiRequest request);
}
