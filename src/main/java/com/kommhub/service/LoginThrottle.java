package com.kommhub.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;

/**
 * Slows down guessing at one account, whatever addresses the guesses come from: after ten wrong passwords, one more
 * try a minute. Devices that are already signed in don't use a password, so this can't lock their owner out.
 */
@Component
public class LoginThrottle {

    public static class TooManyAttemptsException extends AuthenticationException {
        public TooManyAttemptsException() {
            super("Too many failed attempts on this account. Wait a minute and try again.");
        }
    }

    private final Cache<String, Bucket> failures = Caffeine.newBuilder()
            .maximumSize(100_000)
            .expireAfterAccess(Duration.ofHours(1))
            .build();

    public void check(String account) {
        if (bucket(account).getAvailableTokens() < 1) throw new TooManyAttemptsException();
    }

    public void failed(String account) {
        bucket(account).tryConsume(1);
    }

    private Bucket bucket(String account) {
        String key = account == null ? "" : account.strip().toLowerCase(Locale.ROOT);
        return failures.get(key, k -> Bucket.builder()
                .addLimit(limit -> limit.capacity(10).refillGreedy(1, Duration.ofMinutes(1)))
                .build());
    }
}
