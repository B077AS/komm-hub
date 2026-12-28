package com.kommhub.websocket.pending;

import java.util.UUID;
import com.kommhub.websocket.messages.payloads.voice.VoiceConnectedUsersResponsePayload;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class VoiceConnectedUsersPendingRegistry {

    private record Pending(UUID installationId, CompletableFuture<VoiceConnectedUsersResponsePayload> future) {}

    private final Map<String, Pending> pending = new ConcurrentHashMap<>();

    public CompletableFuture<VoiceConnectedUsersResponsePayload> register(String correlationId, UUID installationId) {
        CompletableFuture<VoiceConnectedUsersResponsePayload> future = new CompletableFuture<>();
        pending.put(correlationId, new Pending(installationId, future));
        return future;
    }

    /** Completes the request, but only for the installation it was sent to. */
    public void complete(String correlationId, UUID installationId, VoiceConnectedUsersResponsePayload payload) {
        Pending request = pending.get(correlationId);
        if (request != null && request.installationId().equals(installationId)
                && pending.remove(correlationId, request)) {
            request.future().complete(payload);
        }
    }

    public void cancel(String correlationId) {
        Pending request = pending.remove(correlationId);
        if (request != null) request.future().cancel(true);
    }
}