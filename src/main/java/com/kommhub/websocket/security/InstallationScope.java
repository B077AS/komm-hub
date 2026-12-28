package com.kommhub.websocket.security;

import com.kommhub.repository.ServerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.UUID;

/** What a connected installation is allowed to speak about: the servers it hosts, and nothing else. */
@Slf4j
@Component
@RequiredArgsConstructor
public class InstallationScope {

    private final ServerRepository serverRepository;

    public static UUID installationId(WebSocketSession session) {
        return (UUID) session.getAttributes().get("installationId");
    }

    public boolean hosts(WebSocketSession session, UUID serverId) {
        UUID installationId = installationId(session);
        boolean hosts = installationId != null && serverId != null && serverRepository.findById(serverId)
                .map(server -> installationId.equals(server.getInstallationId()))
                .orElse(false);
        if (!hosts) {
            log.warn("Rejected message - installationId={} does not host serverId={}", installationId, serverId);
        }
        return hosts;
    }
}
