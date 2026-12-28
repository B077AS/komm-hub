package com.kommhub.service.auth;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

/** The nonces apps sign to log in. Each one works once; the size limit only keeps memory bounded. */
@Component
public class DeviceChallenges {

    private final SecureRandom random = new SecureRandom();

    private final Cache<String, Boolean> open = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofMinutes(2))
            .build();

    public String create() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        open.put(nonce, true);
        return nonce;
    }

    public boolean consume(String nonce) {
        return nonce != null && open.asMap().remove(nonce) != null;
    }
}
