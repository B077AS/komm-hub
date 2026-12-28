package com.kommhub.service.auth;

import com.kommhub.repository.ServerMemberRepository;
import com.kommhub.repository.ServerRepository;
import com.kommhub.websocket.managers.InstallationSessionsManager;
import com.kommhub.websocket.messages.WsMessageType;
import com.kommhub.websocket.messages.payloads.auth.UserSignedOutPayload;
import com.kommhub.websocket.security.AppHandshakeInterceptor;
import com.kommhub.websocket.senders.AppMessageSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class UserSignOutListener {

    private final AppSessions appSessions;
    private final AppMessageSender appMessageSender;
    private final ServerMemberRepository serverMemberRepository;
    private final ServerRepository serverRepository;
    private final InstallationSessionsManager installationSessionsManager;

    /** After the commit, so nobody who asks in response still finds the device. */
    @TransactionalEventListener(fallbackExecution = true)
    public void onSignedOut(UserSignedOutEvent event) {
        UUID userId = event.userId();
        if (event.deviceId() == null) {
            appSessions.endUser(userId);
        } else {
            appSessions.endDevice(event.deviceId());
        }
        closeConnection(userId, event.deviceId());

        serverMemberRepository.findByUserId(userId).stream()
                .map(member -> serverRepository.findById(member.getServerId()).orElse(null))
                .filter(Objects::nonNull)
                .map(server -> server.getInstallationId())
                .filter(Objects::nonNull)
                .distinct()
                .filter(installationSessionsManager::isServerOnline)
                .forEach(installationId -> installationSessionsManager.dispatchToInstallation(
                        WsMessageType.USER_SIGNED_OUT, installationId,
                        new UserSignedOutPayload(userId, event.publicKey())));
    }

    private void closeConnection(UUID userId, UUID deviceId) {
        WebSocketSession session = appMessageSender.getSessions().get(userId);
        if (session == null) return;
        if (deviceId != null && !deviceId.equals(session.getAttributes().get(AppHandshakeInterceptor.ATTR_DEVICE_ID))) {
            return;
        }
        try {
            session.close(CloseStatus.POLICY_VIOLATION);
        } catch (IOException e) {
            log.warn("Could not close the connection of user {}: {}", userId, e.getMessage());
        }
    }
}
