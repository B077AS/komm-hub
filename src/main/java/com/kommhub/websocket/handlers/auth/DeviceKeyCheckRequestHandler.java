package com.kommhub.websocket.handlers.auth;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.kommhub.model.db.Server;
import com.kommhub.repository.ServerMemberRepository;
import com.kommhub.repository.ServerRepository;
import com.kommhub.repository.UserDeviceRepository;
import com.kommhub.websocket.security.InstallationScope;
import com.kommhub.websocket.interfaces.InstallationInboundMessageHandler;
import com.kommhub.websocket.messages.WsMessageType;
import com.kommhub.websocket.messages.payloads.auth.DeviceKeyCheckRequestPayload;
import com.kommhub.websocket.messages.payloads.auth.DeviceKeyCheckResponsePayload;
import com.kommhub.websocket.senders.InstallationMessageSender;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

@Component
@RequiredArgsConstructor
public class DeviceKeyCheckRequestHandler implements InstallationInboundMessageHandler {

    private final Gson gson;
    private final UserDeviceRepository userDeviceRepository;
    private final InstallationScope installationScope;
    private final ServerRepository serverRepository;
    private final ServerMemberRepository serverMemberRepository;
    private final InstallationMessageSender installationMessageSender;

    @Override
    public WsMessageType getType() {
        return WsMessageType.DEVICE_KEY_CHECK_REQUEST;
    }

    @Override
    public void handle(WebSocketSession session, JsonObject payload) {
        DeviceKeyCheckRequestPayload request = gson.fromJson(payload, DeviceKeyCheckRequestPayload.class);

        // An installation only gets to ask about members of its own servers.
        boolean valid = installationScope.hosts(session, request.getServerId())
                && serverRepository.findById(request.getServerId())
                        .map(Server::getPendingDeletion)
                        .map(pending -> !pending)
                        .orElse(true)
                && serverMemberRepository.existsByServerIdAndUserId(request.getServerId(), request.getUserId())
                && userDeviceRepository.existsByUserIdAndPublicKey(request.getUserId(), request.getPublicKey());

        installationMessageSender.sendDeviceKeyCheckResult(session, InstallationScope.installationId(session),
                new DeviceKeyCheckResponsePayload(request.getCorrelationId(), valid));
    }
}
