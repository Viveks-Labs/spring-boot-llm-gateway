package com.vlabs.llmgateway.provider;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.vlabs.llmgateway.config.GatewayConfig;
import com.vlabs.llmgateway.config.GatewayProperties;

/**
 * The providers in use, in the order they are tried.
 *
 * <p>It reads {@code provider-order} from application.yml, creates what is needed and checks the settings.
 * If something is wrong, the app stops at startup with a clear message, instead of failing on a user's
 * question later.
 *
 * <p>A service that is configured but not in gateway.provider-order is never created, so it stays off.
 */
@Component
public class ProviderCatalog {

    private static final Logger log = LoggerFactory.getLogger(ProviderCatalog.class);

    private final Map<String, AiProvider> inUse = new LinkedHashMap<>();

    /**
     * @param builtIn the providers with their own class. Spring finds every {@code @Component} that
     *                implements {@link AiProvider} and passes them in as a list
     */
    public ProviderCatalog(List<AiProvider> builtIn, RestClient.Builder builder, GatewayProperties properties) {
        // Step 1: collect every name that could be used. Nothing from openai-compatible is created yet.
        Map<String, Function<RestClient.Builder, AiProvider>> known = new LinkedHashMap<>();
        builtIn.forEach(provider -> known.put(provider.name(), unused -> provider));
        for (GatewayProperties.OpenAiCompatible service : properties.openaiCompatible()) {
            require(service.name(), "gateway.openai-compatible: a service has no name");
            if (known.put(service.name(), b -> create(b, service)) != null) {
                throw new IllegalStateException("gateway.openai-compatible: the name " + service.name()
                        + " is already used. Every name must be different");
            }
        }

        // Step 2: create only the providers named in provider-order, and keep that order.
        if (properties.providerOrder() == null || properties.providerOrder().isEmpty()) {
            throw new IllegalStateException("gateway.provider-order is empty. List at least one provider");
        }
        for (String name : properties.providerOrder()) {
            Function<RestClient.Builder, AiProvider> factory = known.get(name);
            if (factory == null) {
                throw new IllegalStateException("gateway.provider-order contains " + name
                        + ", which is not configured. Configured names: " + known.keySet());
            }
            if (inUse.put(name, factory.apply(builder)) != null) {
                throw new IllegalStateException("gateway.provider-order contains " + name + " twice");
            }
        }
        // Step 3: a provider that charges money must have a price, or its cost would be recorded as 0.
        inUse.values().forEach(provider -> requirePrice(provider, properties));
        log.info("Providers in use, in order: {}", inUse.keySet());
    }

    public List<AiProvider> inOrder() {
        return new ArrayList<>(inUse.values());
    }

    /** The provider with this name, or null if it is not in use. */
    public AiProvider get(String name) {
        return inUse.get(name);
    }

    /** Checks the settings of one service from openai-compatible, then creates its provider. */
    private static AiProvider create(RestClient.Builder builder, GatewayProperties.OpenAiCompatible service) {
        String where = "gateway.openai-compatible, service " + service.name() + ": ";
        require(service.baseUrl(), where + "base-url is missing");
        require(service.model(), where + "model is missing");
        if (service.cloud() == null) {
            throw new IllegalStateException(where + "cloud is missing. Use true for an online service, "
                    + "or false if it runs on this PC. Private questions depend on it");
        }
        if (!service.cloud() && !isThisPc(service.baseUrl())) {
            log.warn("{} has cloud: false, but {} is not on this PC. Private questions will be sent there",
                    service.name(), service.baseUrl());
        }
        return new OpenAiCompatibleProvider(
                GatewayConfig.httpClient(builder, service.baseUrl().replaceAll("/+$", ""),
                        service.connectTimeout(), service.readTimeout()),
                service);
    }

    private static void requirePrice(AiProvider provider, GatewayProperties properties) {
        boolean priced = properties.pricing().stream().anyMatch(price -> price.model().equals(provider.model()));
        if (provider.billed() && !priced) {
            throw new IllegalStateException(provider.name() + " has billing-enabled: true, but gateway.pricing "
                    + "has no price for " + provider.model() + ". Add one, or its cost would show as 0");
        }
    }

    private static void require(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(message);
        }
    }

    /** True if the address points to this computer. */
    private static boolean isThisPc(String baseUrl) {
        String host = URI.create(baseUrl).getHost();
        return host != null && (host.equals("localhost") || host.startsWith("127.") || host.equals("[::1]"));
    }
}
