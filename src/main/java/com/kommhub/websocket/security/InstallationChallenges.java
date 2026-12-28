package com.kommhub.websocket.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

/** The nonces installations sign to connect. Each one is for one installation and works once. */
@Component
public class InstallationChallenges {

    private final SecureRandom random = new SecureRandom();

    private final Cache<String, UUID> open = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofMinutes(2))
            .build();

    public String create(UUID installationId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        open.put(nonce, installationId);
        return nonce;
    }

    public boolean consume(String nonce, UUID installationId) {
        return nonce != null && open.asMap().remove(nonce, installationId);
    }
}
