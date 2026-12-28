package com.kommhub.websocket.messages.payloads.auth;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** Installation → hub: may this key log this user into this server? */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeviceKeyCheckRequestPayload {
    private String correlationId;
    private UUID serverId;
    private UUID userId;
    private String publicKey;
}
