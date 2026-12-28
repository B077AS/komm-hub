package com.kommhub.websocket.handlers.permission;

import com.kommhub.websocket.security.InstallationScope;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.kommhub.websocket.pending.PermissionProxyPendingRegistry;
import com.kommhub.websocket.interfaces.InstallationInboundMessageHandler;
import com.kommhub.websocket.messages.WsMessageType;
import com.kommhub.websocket.messages.payloads.permission.PermProxyResponsePayload;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

@Component
@RequiredArgsConstructor
public class PermCreateCustomRoleResponseHandler implements InstallationInboundMessageHandler {

    private final Gson gson;
    private final PermissionProxyPendingRegistry registry;

    @Override
    public WsMessageType getType() { return WsMessageType.PERM_CREATE_CUSTOM_ROLE_RESPONSE; }

    @Override
    public void handle(WebSocketSession session, JsonObject payload) {
        PermProxyResponsePayload response = gson.fromJson(payload, PermProxyResponsePayload.class);
        registry.complete(response.getCorrelationId(), InstallationScope.installationId(session), response);
    }
}
