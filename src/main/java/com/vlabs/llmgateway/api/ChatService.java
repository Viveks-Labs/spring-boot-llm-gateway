package com.vlabs.llmgateway.api;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.vlabs.llmgateway.cache.ResponseCache;
import com.vlabs.llmgateway.config.GatewayProperties;
import com.vlabs.llmgateway.provider.AiRequest;
import com.vlabs.llmgateway.provider.AiResponse;
import com.vlabs.llmgateway.routing.ProviderRouter;
import com.vlabs.llmgateway.routing.RoutedResponse;
import com.vlabs.llmgateway.usage.CostCalculator;
import com.vlabs.llmgateway.usage.UsageRecord;
import com.vlabs.llmgateway.usage.UsageService;

/**
 * Answers one question. This class shows the whole flow in one place:
 * <ol>
 * <li>Look for a saved answer, unless noCache is true</li>
 * <li>If there is none, let the router ask the providers</li>
 * <li>Save the answer for next time</li>
 * <li>Work out the cost and record the usage</li>
 * </ol>
 */
@Service
public class ChatService {

    private final ResponseCache cache;
    private final ProviderRouter router;
    private final CostCalculator costs;
    private final UsageService usage;
    private final Clock clock;
    private final boolean allowCloudByDefault;

    public ChatService(ResponseCache cache, ProviderRouter router, CostCalculator costs, UsageService usage,
                       Clock clock, GatewayProperties properties) {
        this.cache = cache;
        this.router = router;
        this.costs = costs;
        this.usage = usage;
        this.clock = clock;
        this.allowCloudByDefault = properties.allowCloudByDefault();
    }

    /** Answers the question, from the cache if possible. */
    public ChatReply chat(ChatRequest chat) {
        long start = System.nanoTime();
        AiRequest request = new AiRequest(chat.messages(), chat.temperature(), chat.maxTokens());

        // Step 1: is there a saved answer? noCache = true skips this step.
        if (!Boolean.TRUE.equals(chat.noCache())) {
            Optional<AiResponse> hit = cache.find(request);
            if (hit.isPresent()) {
                return finish(new RoutedResponse(hit.get(), false, Map.of()), true, start);
            }
        }

        // Step 2: ask the providers. If the request doesn't set allowCloud, use the default from application.yml.
        boolean allowCloud = chat.allowCloud() == null ? allowCloudByDefault : chat.allowCloud();
        RoutedResponse routed = router.route(request, allowCloud);
        // Step 3: save the answer. This happens even with noCache, so the newest answer is the one that is kept.
        cache.store(request, routed.response());
        return finish(routed, false, start);
    }

    /** Step 4: work out the time and cost, record the usage, and build the reply. */
    private ChatReply finish(RoutedResponse routed, boolean cached, long start) {
        AiResponse response = routed.response();
        long latencyMs = (System.nanoTime() - start) / 1_000_000;
        boolean fallback = !routed.passedOver().isEmpty();
        BigDecimal actual = costs.actualCost(response, cached);
        BigDecimal paidTier = costs.paidTierCost(response);

        usage.save(new UsageRecord(clock.instant(), response.provider(), response.model(), cached, fallback,
                response.inputTokens(), response.outputTokens(), latencyMs, actual, paidTier));

        return new ChatReply(response.text(), response.provider(), response.model(), cached, fallback,
                routed.fallbackReason(), routed.passedOver(), routed.cloud(),
                response.inputTokens(), response.outputTokens(), latencyMs, actual, paidTier);
    }
}
