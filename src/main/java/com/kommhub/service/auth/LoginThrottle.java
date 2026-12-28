package com.kommhub.service.auth;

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

    /**
     * Takes a try before the password is looked at, so guesses sent at the same moment count one by one. Give it
     * back with {@link #refund} unless the password turned out wrong.
     */
    public void attempt(String account) {
        if (!bucket(account).tryConsume(1)) throw new TooManyAttemptsException();
    }

    public void refund(String account) {
        bucket(account).addTokens(1);
    }

    private Bucket bucket(String account) {
        String key = account == null ? "" : account.strip().toLowerCase(Locale.ROOT);
        return failures.get(key, k -> Bucket.builder()
                .addLimit(limit -> limit.capacity(10).refillGreedy(1, Duration.ofMinutes(1)))
                .build());
    }
}
