package com.vlabs.llmgateway.usage;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.vlabs.llmgateway.config.GatewayProperties;
import com.vlabs.llmgateway.provider.AiProvider;
import com.vlabs.llmgateway.provider.AiResponse;
import com.vlabs.llmgateway.provider.ProviderCatalog;

/**
 * Works out what an answer costs, from its tokens and the {@code pricing} list in application.yml.
 *
 * <p>It gives two figures:
 * <ul>
 * <li>actual cost: what you really pay. This is 0 for local models and free plans</li>
 * <li>paid-tier cost: what the same tokens would cost at normal prices. The difference shows what you save</li>
 * </ul>
 */
@Component
public class CostCalculator {

    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    private final GatewayProperties properties;
    private final ProviderCatalog catalog;
    private final Clock clock;

    public CostCalculator(GatewayProperties properties, ProviderCatalog catalog, Clock clock) {
        this.properties = properties;
        this.catalog = catalog;
        this.clock = clock;
    }

    /**
     * What these tokens would cost at paid prices. Uses the model's own price if it is in
     * gateway.pricing. Otherwise, as for a local model, uses Gemini's price for comparison.
     */
    public BigDecimal paidTierCost(AiResponse response) {
        return currentPrice(response.model())
                .or(() -> currentPrice(properties.gemini().model()))
                .map(price -> cost(price, response))
                .orElse(BigDecimal.ZERO);
    }

    /** What you really pay: nothing, unless the provider that answered has billing on. */
    public BigDecimal actualCost(AiResponse response, boolean cached) {
        AiProvider provider = catalog.get(response.provider());
        return !cached && provider != null && provider.billed() ? paidTierCost(response) : BigDecimal.ZERO;
    }

    /** The price that applies today: the newest entry for this model that has already started. */
    private Optional<GatewayProperties.Price> currentPrice(String model) {
        LocalDate today = LocalDate.now(clock);
        return properties.pricing().stream()
                .filter(price -> price.model().equals(model) && !price.effectiveFrom().isAfter(today))
                .max(Comparator.comparing(GatewayProperties.Price::effectiveFrom));
    }

    /** tokens x price per million / 1,000,000. BigDecimal is used because double is not exact enough for money. */
    private static BigDecimal cost(GatewayProperties.Price price, AiResponse response) {
        BigDecimal input = price.inputPerMillion().multiply(BigDecimal.valueOf(response.inputTokens()));
        BigDecimal output = price.outputPerMillion().multiply(BigDecimal.valueOf(response.outputTokens()));
        return input.add(output).divide(MILLION, 8, RoundingMode.HALF_UP);
    }
}
