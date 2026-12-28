package com.kommhub.model.dto.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeviceLoginRequest {
    private String username;
    private String password;
    private String publicKey;
    private String deviceName;
    private boolean remember;
    private String nonce;
    private String signature;
}
