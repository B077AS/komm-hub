package com.kommhub.websocket.handlers.server;

import com.kommhub.websocket.security.InstallationScope;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.kommhub.model.db.ServerMember;
import com.kommhub.repository.ServerMemberRepository;
import com.kommhub.websocket.interfaces.InstallationInboundMessageHandler;
import com.kommhub.websocket.messages.WsMessageType;
import com.kommhub.websocket.messages.payloads.server.MemberRoleUpdatedPayload;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

@Slf4j
@Component
@RequiredArgsConstructor
public class MemberRoleUpdatedHandler implements InstallationInboundMessageHandler {

    private final Gson gson;
    private final ServerMemberRepository serverMemberRepository;
    private final InstallationScope installationScope;

    @Override
    public WsMessageType getType() {
        return WsMessageType.MEMBER_ROLE_UPDATED;
    }

    @Override
    public void handle(WebSocketSession session, JsonObject payload) {
        MemberRoleUpdatedPayload p = gson.fromJson(payload, MemberRoleUpdatedPayload.class);
        if (!installationScope.hosts(session, p.getServerId())) return;
        ServerMember.Role role = ServerMember.Role.valueOf(p.getNewRole());
        serverMemberRepository.findByUserIdAndServerId(p.getUserId(), p.getServerId())
                .ifPresent(member -> {
                    // Ownership is the hub's to decide, never an installation's.
                    if (role == ServerMember.Role.OWNER || member.getRole() == ServerMember.Role.OWNER) {
                        log.warn("Rejected owner role change for userId={} in serverId={}",
                                p.getUserId(), p.getServerId());
                        return;
                    }
                    member.setRole(role);
                    serverMemberRepository.save(member);
                    log.info("Updated hub role for userId={} in serverId={} to {}", p.getUserId(), p.getServerId(), p.getNewRole());
                });
    }
}
