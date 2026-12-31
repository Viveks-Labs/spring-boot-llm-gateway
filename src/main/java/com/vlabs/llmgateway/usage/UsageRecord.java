package com.vlabs.llmgateway.usage;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One row in the usage_record table: one answered question, with its tokens and cost.
 *
 * <p>The question and the answer are <b>never</b> stored, only the numbers. So the database holds nothing private.
 *
 * <p>Hibernate creates the table automatically from this class ({@code ddl-auto: update}).
 */
@Entity
@Table(name = "usage_record")
public class UsageRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private String provider;

    @Column(nullable = false)
    private String model;

    @Column(nullable = false)
    private boolean cacheHit;

    @Column(nullable = false)
    private boolean fallback;

    private int inputTokens;
    private int outputTokens;
    private long latencyMs;

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal actualCostUsd;

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal paidTierCostUsd;

    /** For JPA only. */
    protected UsageRecord() {
    }

    public UsageRecord(Instant createdAt, String provider, String model, boolean cacheHit, boolean fallback,
                       int inputTokens, int outputTokens, long latencyMs,
                       BigDecimal actualCostUsd, BigDecimal paidTierCostUsd) {
        this.createdAt = createdAt;
        this.provider = provider;
        this.model = model;
        this.cacheHit = cacheHit;
        this.fallback = fallback;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        this.latencyMs = latencyMs;
        this.actualCostUsd = actualCostUsd;
        this.paidTierCostUsd = paidTierCostUsd;
    }
}
