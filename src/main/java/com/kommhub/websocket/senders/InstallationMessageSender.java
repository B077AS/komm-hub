package com.kommhub.websocket.senders;

import com.kommhub.websocket.messages.payloads.auth.DeviceKeyCheckResponsePayload;
import com.google.gson.Gson;
import com.kommhub.repository.ServerRepository;
import com.kommhub.websocket.messages.WsInstallationMessage;
import com.kommhub.websocket.messages.WsMessageType;
import com.kommhub.websocket.messages.payloads.installation.AddressUpdatePayload;
import com.kommhub.websocket.messages.payloads.server.SyncRecapPayload;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class InstallationMessageSender {

    private final Gson gson;
    private final ServerRepository serverRepository;

    public void sendSyncRecap(WebSocketSession session, UUID installationId) {
        var servers = serverRepository.findServersByInstallationId(installationId);
        var members = serverRepository.findMembersByInstallationId(installationId);
        var pendingDeletions = serverRepository.findPendingDeletionServerIdsByInstallationId(installationId);

        send(session, installationId, WsInstallationMessage.builder()
                .type(WsMessageType.SYNC_RECAP)
                .payload(SyncRecapPayload.builder()
                        .serversList(servers)
                        .membersList(members)
                        .pendingDeletionServerIds(pendingDeletions)
                        .build())
                .build());
    }

    /** Tells an installation the address players use for it, so its voice server can advertise the current one. */
    public void sendAddressUpdate(WebSocketSession session, UUID installationId, String publicAddress) {
        send(session, installationId, WsInstallationMessage.builder()
                .type(WsMessageType.ADDRESS_UPDATE)
                .payload(AddressUpdatePayload.builder().publicAddress(publicAddress).build())
                .build());
    }

    public void sendDeviceKeyCheckResult(WebSocketSession session, UUID installationId,
                                         DeviceKeyCheckResponsePayload result) {
        send(session, installationId, WsInstallationMessage.builder()
                .type(WsMessageType.DEVICE_KEY_CHECK_RESPONSE)
                .payload(result)
                .build());
    }

    private void send(WebSocketSession session, UUID installationId, Object message) {
        try {
            session.sendMessage(new TextMessage(gson.toJson(message)));
        } catch (Exception e) {
            log.warn("Failed to send message to installationId={}: {}", installationId, e.getMessage());
        }
    }
}
