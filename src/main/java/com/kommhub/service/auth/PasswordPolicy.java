package com.kommhub.service.auth;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

/** What a new password has to be: long enough, and not one that is already in leaked lists. Existing ones keep working. */
@Slf4j
@Component
public class PasswordPolicy {

    public static final int MIN_LENGTH = 6;

    /** BCrypt reads no further than this. */
    private static final int MAX_BYTES = 72;

    private static final String BREACH_LIST_URL = "https://api.pwnedpasswords.com/range/";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    /** @throws IllegalStateException saying what is wrong with it */
    public void check(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw new IllegalStateException("Password must be at least " + MIN_LENGTH + " characters");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new IllegalStateException("Password is too long");
        }
        if (isLeaked(password)) {
            throw new IllegalStateException(
                    "This password appears in leaked password lists. Please choose another one.");
        }
    }

    /**
     * Asks Have I Been Pwned with the first five characters of the SHA-1 only, which says nothing about the password.
     * When the service can't be reached the password is accepted: registering must not depend on it.
     */
    private boolean isLeaked(String password) {
        try {
            String hash = HexFormat.of().withUpperCase().formatHex(
                    MessageDigest.getInstance("SHA-1").digest(password.getBytes(StandardCharsets.UTF_8)));
            HttpRequest request = HttpRequest.newBuilder(URI.create(BREACH_LIST_URL + hash.substring(0, 5)))
                    .timeout(Duration.ofSeconds(3))
                    .header("Add-Padding", "true")
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return false;
            String suffix = hash.substring(5) + ":";
            // Padding lines have a count of zero
            return response.body().lines().anyMatch(line -> line.startsWith(suffix) && !line.endsWith(":0"));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (NoSuchAlgorithmException | java.io.IOException | IllegalArgumentException e) {
            log.warn("Could not check a password against leaked lists: {}", e.getMessage());
            return false;
        }
    }
}
