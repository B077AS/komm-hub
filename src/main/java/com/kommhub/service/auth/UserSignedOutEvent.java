package com.kommhub.service.auth;

import java.util.UUID;

/**
 * A device of the account was removed, or all of them when both are null.
 */
public record UserSignedOutEvent(UUID userId, UUID deviceId, String publicKey) {}
