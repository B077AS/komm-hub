package com.kommhub.websocket.pending;

import java.util.UUID;
import com.kommhub.websocket.messages.payloads.permission.PermProxyResponsePayload;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PermissionProxyPendingRegistry {

    private record Pending(UUID installationId, CompletableFuture<PermProxyResponsePayload> future) {}

    private final Map<String, Pending> pending = new ConcurrentHashMap<>();

    public CompletableFuture<PermProxyResponsePayload> register(String correlationId, UUID installationId) {
        CompletableFuture<PermProxyResponsePayload> future = new CompletableFuture<>();
        pending.put(correlationId, new Pending(installationId, future));
        return future;
    }

    /** Completes the request, but only for the installation it was sent to. */
    public void complete(String correlationId, UUID installationId, PermProxyResponsePayload response) {
        Pending request = pending.get(correlationId);
        if (request != null && request.installationId().equals(installationId)
                && pending.remove(correlationId, request)) {
            request.future().complete(response);
        }
    }

    public void cancel(String correlationId) {
        Pending request = pending.remove(correlationId);
        if (request != null) request.future().cancel(true);
    }
}
