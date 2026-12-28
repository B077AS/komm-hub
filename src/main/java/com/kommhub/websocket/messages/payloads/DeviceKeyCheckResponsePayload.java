package com.kommhub.websocket.messages.payloads;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeviceKeyCheckResponsePayload {
    private String correlationId;
    private boolean valid;
}
