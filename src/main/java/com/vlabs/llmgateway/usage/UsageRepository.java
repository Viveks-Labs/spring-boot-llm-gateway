package com.vlabs.llmgateway.usage;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Reads and writes the usage_record table.
 *
 * <p>There is no code to write here. Spring Data creates the class that does the work, including save,
 * findAll and deleteAll from {@link JpaRepository}.
 */
public interface UsageRepository extends JpaRepository<UsageRecord, Long> {

    /** Spring Data writes this query from the method name: count the rows where fallback is true. */
    long countByFallbackTrue();

    /** Adds up the numbers for each provider, with cache hits counted separately. */
    @Query("""
            select u.provider as provider, u.cacheHit as cacheHit, count(u) as requests,
                   sum(u.inputTokens) as inputTokens, sum(u.outputTokens) as outputTokens,
                   sum(u.actualCostUsd) as actualCostUsd, sum(u.paidTierCostUsd) as paidTierCostUsd
            from UsageRecord u
            group by u.provider, u.cacheHit
            order by u.provider, u.cacheHit
            """)
    List<Totals> totals();

    /** One row of the result above. Each getter matches a name after "as" in the query. */
    interface Totals {
        String getProvider();

        boolean getCacheHit();

        long getRequests();

        long getInputTokens();

        long getOutputTokens();

        BigDecimal getActualCostUsd();

        BigDecimal getPaidTierCostUsd();
    }
}
