package com.kommhub.websocket.handlers.dm;

import java.util.List;
import java.util.stream.Stream;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.kommhub.model.db.DirectMessage;
import com.kommhub.model.db.User;
import com.kommhub.repository.FriendRepository;
import com.kommhub.repository.UserRepository;
import com.kommhub.service.social.DirectMessageService;
import com.kommhub.websocket.session.WsSessionUtil;
import com.kommhub.websocket.interfaces.AppInboundMessageHandler;
import com.kommhub.websocket.senders.AppMessageSender;
import com.kommhub.websocket.messages.WsAppMessage;
import com.kommhub.websocket.messages.WsMessageType;
import com.kommhub.websocket.messages.payloads.dm.DmReceivedPayload;
import com.kommhub.websocket.messages.payloads.dm.DmSendRejectedPayload;
import com.kommhub.websocket.messages.payloads.dm.DmSentPayload;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class DmSentHandler implements AppInboundMessageHandler {

    private static final int MAX_MESSAGE_LENGTH = 2000;
    private static final int MAX_CODE_MESSAGE_LENGTH = 50000;

    private final Gson gson;
    private final DirectMessageService directMessageService;
    private final AppMessageSender appMessageSender;
    private final FriendRepository friendRepository;
    private final UserRepository userRepository;

    @Override
    public WsMessageType getType() {
        return WsMessageType.DM_SENT;
    }

    @Override
    public void handle(WebSocketSession session, JsonObject payload) {
        UUID senderId = WsSessionUtil.getUserId(session);
        if (senderId == null) return;

        DmSentPayload sent = gson.fromJson(payload, DmSentPayload.class);
        if (sent.getRecipientId() == null) {
            log.warn("DM_SENT denied: missing recipientId (senderId={})", senderId);
            return;
        }

        if (senderId.equals(sent.getRecipientId())) {
            log.warn("DM_SENT denied: user {} attempted to message themselves", senderId);
            return;
        }

        User recipient = userRepository.findById(sent.getRecipientId()).orElse(null);
        if (recipient == null) {
            log.warn("DM_SENT denied: recipient {} not found (senderId={})", sent.getRecipientId(), senderId);
            return;
        }

        if (!isDeliveryAllowed(senderId, recipient)) {
            log.info("DM_SENT rejected by privacy ({}): {} → {}",
                    recipient.getDmPrivacy(), senderId, recipient.getUserId());
            appMessageSender.sendToUser(senderId, new WsAppMessage(
                    WsMessageType.DM_SEND_REJECTED, buildRejection(recipient)));
            return;
        }

        int maxLength = sent.getMessageType() == DirectMessage.MessageType.CODE
                ? MAX_CODE_MESSAGE_LENGTH : MAX_MESSAGE_LENGTH;
        if (sent.getContent() != null && sent.getContent().length() > maxLength) {
            log.warn("DM_SENT denied: content exceeds {} chars (senderId={})", maxLength, senderId);
            return;
        }

        DmReceivedPayload received = directMessageService.save(senderId, sent);
        log.debug("DM saved: {} → {}, messageId={}", senderId, sent.getRecipientId(), received.getMessageId());

        UUID recipientId = sent.getRecipientId();
        deliver(received, Stream.of(senderId, recipientId).filter(id -> !appMessageSender.needsInlineImages(id)).toList());

        // A picture is not part of the message: whoever wants to see it downloads it. Only older clients, which
        // cannot, get it inside.
        List<UUID> older = Stream.of(senderId, recipientId).filter(appMessageSender::needsInlineImages).toList();
        if (older.isEmpty()) return;
        received.setFile64(directMessageService.inlineImage(received));
        deliver(received, older);
    }

    private void deliver(DmReceivedPayload message, List<UUID> userIds) {
        appMessageSender.sendToUsers(userIds, new WsAppMessage(WsMessageType.DM_RECEIVED, message));
    }

    private boolean isDeliveryAllowed(UUID senderId, User recipient) {
        User.DmPrivacy privacy = recipient.getDmPrivacy() != null
                ? recipient.getDmPrivacy() : User.DmPrivacy.EVERYONE;
        return switch (privacy) {
            case EVERYONE -> true;
            case FRIENDS_ONLY -> friendRepository.areFriends(senderId, recipient.getUserId());
            case NONE -> false;
        };
    }

    private DmSendRejectedPayload buildRejection(User recipient) {
        User.DmPrivacy privacy = recipient.getDmPrivacy() != null
                ? recipient.getDmPrivacy() : User.DmPrivacy.EVERYONE;
        String name = recipient.getUsername();
        String description = switch (privacy) {
            case FRIENDS_ONLY -> name + " only accepts direct messages from friends.";
            case NONE -> name + " isn't accepting direct messages right now.";
            case EVERYONE -> "Your message could not be delivered.";
        };
        return DmSendRejectedPayload.builder()
                .recipientId(recipient.getUserId())
                .title("Message not delivered")
                .description(description)
                .build();
    }
}
