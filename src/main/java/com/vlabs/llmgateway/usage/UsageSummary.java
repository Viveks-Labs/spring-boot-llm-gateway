package com.vlabs.llmgateway.usage;

import java.math.BigDecimal;
import java.util.List;

/**
 * The reply of GET /v1/usage: totals since the database was created.
 *
 * @param cacheHitRate    from 0 to 1, so 0.25 means that a quarter of the answers came from the cache
 * @param fallbacks       how often the first provider could not answer
 * @param actualCostUsd   what you paid
 * @param paidTierCostUsd what the same answers would cost at normal prices
 * @param savedUsd        the difference
 */
public record UsageSummary(
        long requests,
        long cacheHits,
        double cacheHitRate,
        long fallbacks,
        BigDecimal actualCostUsd,
        BigDecimal paidTierCostUsd,
        BigDecimal savedUsd,
        List<ProviderUsage> providers) {

    /** Real calls only. Cache hits are counted above, because no provider was called. */
    public record ProviderUsage(String provider, long requests, long inputTokens, long outputTokens,
                                BigDecimal actualCostUsd, BigDecimal paidTierCostUsd) {
    }
}
