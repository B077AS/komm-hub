package com.kommhub.service.auth;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The signed-in apps. A session token is random and means nothing by itself; it doesn't run out. It ends when the app's
 * WebSocket closes, when the same device opens another one, when the device is removed, and when the hub restarts. The
 * app gets the next one by signing a challenge with its device key.
 */
@Component
public class AppSessions {

    public record Session(UUID userId, UUID deviceId) {}

    private final SecureRandom random = new SecureRandom();
    private final Map<String, Session> sessions = new HashMap<>();
    private final Map<UUID, String> byDevice = new HashMap<>();

    public synchronized String open(UUID userId, UUID deviceId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        String previous = byDevice.put(deviceId, token);
        if (previous != null) sessions.remove(previous);
        sessions.put(token, new Session(userId, deviceId));
        return token;
    }

    public synchronized Optional<Session> find(String token) {
        return Optional.ofNullable(sessions.get(token));
    }

    public synchronized void close(String token) {
        Session session = sessions.remove(token);
        if (session != null) byDevice.remove(session.deviceId(), token);
    }

    public synchronized boolean isOpen(UUID deviceId) {
        return byDevice.containsKey(deviceId);
    }

    public synchronized void endDevice(UUID deviceId) {
        String token = byDevice.remove(deviceId);
        if (token != null) sessions.remove(token);
    }

    public synchronized void endUser(UUID userId) {
        sessions.values().removeIf(s -> s.userId().equals(userId));
        byDevice.values().retainAll(sessions.keySet());
    }
}
