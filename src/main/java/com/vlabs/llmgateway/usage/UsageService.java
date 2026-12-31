package com.vlabs.llmgateway.usage;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Saves the usage of each request and adds up the totals for GET /v1/usage. */
@Service
public class UsageService {

    private static final Logger log = LoggerFactory.getLogger(UsageService.class);

    private final UsageRepository repository;

    public UsageService(UsageRepository repository) {
        this.repository = repository;
    }

    /** A database problem must not cost the user their answer, so it is only logged. */
    public void save(UsageRecord record) {
        try {
            repository.save(record);
        } catch (RuntimeException e) {
            log.error("Could not save usage", e);
        }
    }

    /** Builds the totals. */
    public UsageSummary summary() {
        List<UsageRepository.Totals> totals = repository.totals();
        long requests = totals.stream().mapToLong(UsageRepository.Totals::getRequests).sum();
        long cacheHits = totals.stream()
                .filter(UsageRepository.Totals::getCacheHit)
                .mapToLong(UsageRepository.Totals::getRequests)
                .sum();
        BigDecimal actual = sum(totals, UsageRepository.Totals::getActualCostUsd);
        BigDecimal paidTier = sum(totals, UsageRepository.Totals::getPaidTierCostUsd);

        return new UsageSummary(
                requests,
                cacheHits,
                requests == 0 ? 0 : Math.round(1000.0 * cacheHits / requests) / 1000.0,
                repository.countByFallbackTrue(),
                actual,
                paidTier,
                paidTier.subtract(actual),
                totals.stream()
                        .filter(t -> !t.getCacheHit())
                        .map(t -> new UsageSummary.ProviderUsage(t.getProvider(), t.getRequests(),
                                t.getInputTokens(), t.getOutputTokens(),
                                t.getActualCostUsd(), t.getPaidTierCostUsd()))
                        .toList());
    }

    private static BigDecimal sum(List<UsageRepository.Totals> totals,
                                  Function<UsageRepository.Totals, BigDecimal> field) {
        return totals.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
