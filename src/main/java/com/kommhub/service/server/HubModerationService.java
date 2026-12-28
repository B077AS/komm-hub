package com.kommhub.service.server;

import com.kommhub.websocket.messages.payloads.moderation.BanUserNotificationPayload;
import com.kommhub.websocket.messages.payloads.moderation.GetBansRequestPayload;
import com.kommhub.websocket.messages.payloads.moderation.KickUserNotificationPayload;
import com.kommhub.websocket.messages.payloads.moderation.UnbanUserNotificationPayload;
import com.kommhub.websocket.messages.payloads.permission.PermProxyResponsePayload;
import com.google.gson.JsonElement;
import com.kommhub.model.permissions.Permission;
import com.kommhub.model.db.ServerMember;
import com.kommhub.repository.ServerMemberRepository;
import com.kommhub.websocket.pending.ModerationProxyPendingRegistry;
import com.kommhub.websocket.managers.InstallationSessionsManager;
import com.kommhub.websocket.messages.WsMessageType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Slf4j
@Service
@RequiredArgsConstructor
public class HubModerationService {

    private final ServerMemberRepository serverMemberRepository;
    private final InstallationSessionsManager installationSessionsManager;
    private final ModerationProxyPendingRegistry pendingRegistry;
    private final PermissionProxyService permissionProxyService;

    private static final int TIMEOUT_MS = 5000;

    public PermProxyResponsePayload getBannedUsers(UUID installationId, UUID serverId, UUID userId) {
        String cid = UUID.randomUUID().toString();
        var future = pendingRegistry.register(cid, installationId);
        installationSessionsManager.dispatchToInstallation(WsMessageType.GET_BANS_REQUEST, installationId,
                GetBansRequestPayload.builder()
                        .correlationId(cid).serverId(serverId).userId(userId).build());
        try {
            return future.get(TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            log.warn("Timeout waiting for GET_BANS_RESPONSE: installationId={}", installationId);
            pendingRegistry.cancel(cid);
            return PermProxyResponsePayload.builder().success(false).error("Installation did not respond in time").build();
        } catch (Exception e) {
            log.error("Error waiting for GET_BANS_RESPONSE", e);
            pendingRegistry.cancel(cid);
            return PermProxyResponsePayload.builder().success(false).error(e.getMessage()).build();
        }
    }

    /**
     * Permissions and the ban list live on the installation, so nothing here can be decided, or made to stick,
     * while it is away.
     */
    public void requirePermission(UUID installationId, UUID serverId, UUID userId, Permission permission) {
        if (!installationSessionsManager.isServerOnline(installationId)) {
            throw new IllegalStateException("The server is offline");
        }
        if (!permissionProxyService.hasPermission(installationId, serverId, userId, permission)) {
            throw new IllegalStateException("Missing permission: " + permission.name());
        }
    }

    /** False when the installation can't be asked. */
    public boolean isBanned(UUID installationId, UUID serverId, UUID userId) {
        if (!installationSessionsManager.isServerOnline(installationId)) return false;
        PermProxyResponsePayload result = getBannedUsers(installationId, serverId, userId);
        if (!result.isSuccess() || result.getData() == null || !result.getData().isJsonArray()) return false;
        for (JsonElement ban : result.getData().getAsJsonArray()) {
            if (userId.toString().equals(ban.getAsJsonObject().get("userId").getAsString())) return true;
        }
        return false;
    }

    @Transactional
    public void banUser(UUID serverId, UUID installationId, UUID requesterId, UUID targetUserId, String reason) {
        if (requesterId.equals(targetUserId)) {
            throw new IllegalStateException("You cannot ban yourself");
        }
        requirePermission(installationId, serverId, requesterId, Permission.BAN_USERS);

        ServerMember requesterMember = serverMemberRepository.findByUserIdAndServerId(requesterId, serverId).orElse(null);
        ServerMember targetMember = serverMemberRepository.findByUserIdAndServerId(targetUserId, serverId).orElse(null);
        if (requesterMember == null || targetMember == null) return;

        if (roleOrdinal(requesterMember.getRole()) <= roleOrdinal(targetMember.getRole())) {
            log.warn("BAN: userId={} (role={}) cannot ban userId={} (role={})",
                    requesterId, requesterMember.getRole(), targetUserId, targetMember.getRole());
            throw new IllegalStateException("Insufficient role to ban this user");
        }

        serverMemberRepository.delete(targetMember);

        installationSessionsManager.dispatchToInstallation(WsMessageType.BAN_USER_NOTIFICATION, installationId,
                BanUserNotificationPayload.builder()
                        .serverId(serverId)
                        .targetUserId(targetUserId)
                        .requesterId(requesterId)
                        .reason(reason)
                        .build());

        log.info("BAN: requesterId={} banned userId={} from serverId={}", requesterId, targetUserId, serverId);
    }

    @Transactional
    public void unbanUser(UUID serverId, UUID installationId, UUID requesterId, UUID targetUserId) {
        requirePermission(installationId, serverId, requesterId, Permission.BAN_USERS);
        installationSessionsManager.dispatchToInstallation(WsMessageType.UNBAN_USER_NOTIFICATION, installationId,
                UnbanUserNotificationPayload.builder()
                        .serverId(serverId)
                        .targetUserId(targetUserId)
                        .build());

        log.info("UNBAN: requesterId={} unbanned userId={} from serverId={}", requesterId, targetUserId, serverId);
    }

    @Transactional
    public void kickUser(UUID serverId, UUID installationId, UUID requesterId, UUID targetUserId) {
        if (requesterId.equals(targetUserId)) {
            throw new IllegalStateException("You cannot kick yourself");
        }
        requirePermission(installationId, serverId, requesterId, Permission.KICK_USERS);

        ServerMember requesterMember = serverMemberRepository.findByUserIdAndServerId(requesterId, serverId).orElse(null);
        ServerMember targetMember = serverMemberRepository.findByUserIdAndServerId(targetUserId, serverId).orElse(null);
        if (requesterMember == null || targetMember == null) return;

        if (roleOrdinal(requesterMember.getRole()) <= roleOrdinal(targetMember.getRole())) {
            log.warn("KICK: userId={} (role={}) cannot kick userId={} (role={})",
                    requesterId, requesterMember.getRole(), targetUserId, targetMember.getRole());
            throw new IllegalStateException("Insufficient role to kick this user");
        }

        serverMemberRepository.delete(targetMember);

        if (installationSessionsManager.isServerOnline(installationId)) {
            installationSessionsManager.dispatchToInstallation(WsMessageType.KICK_USER_NOTIFICATION, installationId,
                    KickUserNotificationPayload.builder()
                            .serverId(serverId)
                            .targetUserId(targetUserId)
                            .requesterId(requesterId)
                            .build());
        }

        log.info("KICK: requesterId={} kicked userId={} from serverId={}", requesterId, targetUserId, serverId);
    }

    private int roleOrdinal(ServerMember.Role role) {
        return switch (role) {
            case OWNER -> 3;
            case ADMIN -> 2;
            case MODERATOR -> 1;
            case MEMBER -> 0;
        };
    }
}
