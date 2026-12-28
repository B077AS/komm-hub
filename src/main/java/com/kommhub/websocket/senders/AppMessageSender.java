package com.kommhub.websocket.senders;

import com.kommhub.websocket.session.WsSessionUtil;
import java.util.Collection;
import com.google.gson.Gson;
import com.kommhub.websocket.messages.WsAppMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
@RequiredArgsConstructor
public class AppMessageSender {

    private final Gson gson;

    private final Map<UUID, WebSocketSession> userSessions = new ConcurrentHashMap<>();

    public void register(UUID userId, WebSocketSession session) {
        userSessions.put(userId, session);
    }

    public boolean unregister(UUID userId, WebSocketSession session) {
        return userSessions.remove(userId, session);
    }

    public WebSocketSession getSession(UUID userId) {
        return userSessions.get(userId);
    }

    public boolean isOnline(UUID userId) {
        return userSessions.containsKey(userId);
    }

    public void sendToUser(UUID userId, WsAppMessage message) {
        WebSocketSession session = userSessions.get(userId);
        if (session != null && session.isOpen()) sendTo(session, new TextMessage(gson.toJson(message)));
    }

    /** Sends to those of the users who are online. The message is serialized once, however many there are. */
    public void sendToUsers(Collection<UUID> userIds, WsAppMessage message) {
        TextMessage text = null;
        for (UUID userId : userIds) {
            WebSocketSession session = userSessions.get(userId);
            if (session == null || !session.isOpen()) continue;
            if (text == null) text = new TextMessage(gson.toJson(message));
            sendTo(session, text);
        }
    }

    /** Whether the user is connected with a client that needs pictures inside the messages. */
    public boolean needsInlineImages(UUID userId) {
        WebSocketSession session = userSessions.get(userId);
        return session != null && !WsSessionUtil.fetchesImages(session);
    }

    public void broadcast(WsAppMessage message) {
        TextMessage text = new TextMessage(gson.toJson(message));
        userSessions.values().forEach(s -> sendTo(s, text));
    }

    public Map<UUID, WebSocketSession> getSessions() {
        return userSessions;
    }

    private void sendTo(WebSocketSession session, TextMessage message) {
        try {
            session.sendMessage(message);
        } catch (Exception e) {
            // Never let one recipient's broken connection fail the caller, who is often serving someone else's.
            log.warn("Failed to send to session {}: {}", session.getId(), e.getMessage());
        }
    }
}
