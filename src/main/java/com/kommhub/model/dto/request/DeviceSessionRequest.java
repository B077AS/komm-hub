package com.kommhub.model.dto.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeviceSessionRequest {
    private String publicKey;
    private String nonce;
    private String signature;
}
