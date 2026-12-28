package com.kommhub.websocket.messages.payloads.dm;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DmReactionRemovedPayload {

    private UUID messageId;
    private UUID userId;
    private String emoji;
    private UUID conversationPartnerId;
}
