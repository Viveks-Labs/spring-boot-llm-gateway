package com.vlabs.llmgateway.cache;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import com.vlabs.llmgateway.config.GatewayProperties;
import com.vlabs.llmgateway.provider.AiRequest;
import com.vlabs.llmgateway.provider.AiResponse;
import com.vlabs.llmgateway.provider.ChatMessage;

/**
 * Keeps recent answers in memory, so a repeated question is answered at once without asking a model.
 *
 * <p>This saves time, and it saves the limited number of free requests that online services allow.
 *
 * <p>Good to know:
 * <ul>
 * <li>Answers are removed after {@code ttl} (1 hour), or when there are more than {@code max-entries}</li>
 * <li>The cache is only in memory, so it is empty after a restart</li>
 * <li>A question matches only if the whole conversation and its settings are exactly the same</li>
 * </ul>
 */
@Component
public class ResponseCache {

    private final Cache<String, AiResponse> cache;

    public ResponseCache(GatewayProperties properties) {
        this.cache = Caffeine.newBuilder()
                .expireAfterWrite(properties.cache().ttl())
                .maximumSize(properties.cache().maxEntries())
                .build();
    }

    /** The saved answer to this exact question, if there is one. */
    public Optional<AiResponse> find(AiRequest request) {
        return Optional.ofNullable(cache.getIfPresent(key(request)));
    }

    /** Saves an answer. An older answer to the same question is replaced. */
    public void store(AiRequest request, AiResponse response) {
        cache.put(key(request), response);
    }

    /** Removes every saved answer and returns how many there were. */
    public long clear() {
        cache.cleanUp();   // drop expired answers first, so they aren't counted
        long count = cache.estimatedSize();
        cache.invalidateAll();
        return count;
    }

    /**
     * Turns everything that affects the answer into one short, fixed-length key (a SHA-256 hash).
     * The same question always gives the same key, and a different question gives a different one.
     */
    static String key(AiRequest request) {
        MessageDigest digest = sha256();
        for (ChatMessage message : request.messages()) {
            add(digest, message.role());
            add(digest, message.content());
        }
        add(digest, "temperature=" + request.temperature());
        add(digest, "maxTokens=" + request.maxTokens());
        return HexFormat.of().formatHex(digest.digest());
    }

    /** The length goes in first, so "ab"+"c" and "a"+"bc" get different keys. */
    private static void add(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
