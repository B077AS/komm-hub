package com.kommhub.service.auth;

import com.kommhub.model.db.User;
import com.kommhub.model.db.UserDevice;
import com.kommhub.model.dto.request.DeviceLoginRequest;
import com.kommhub.model.dto.request.DeviceSessionRequest;
import com.kommhub.model.dto.request.LoginRequest;
import com.kommhub.repository.UserDeviceRepository;
import com.kommhub.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Signing apps in: with the password once, which records the device's key, then with that key alone. */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceService {

    private static final int MAX_DEVICES_PER_USER = 25;

    private final UserDeviceRepository devices;
    private final UserRepository userRepository;
    private final AuthService authService;
    private final DeviceChallenges challenges;
    private final AppSessions sessions;
    private final ApplicationEventPublisher events;

    /** @return the token of the new session */
    @Transactional
    public String login(DeviceLoginRequest request) {
        requireProof(request.getPublicKey(), request.getNonce(), request.getSignature());
        User user = authService.login(LoginRequest.builder()
                .username(request.getUsername())
                .password(request.getPassword())
                .build());

        devices.findByPublicKey(request.getPublicKey()).ifPresent(existing -> {
            drop(existing);
            devices.flush();
        });
        forgetStale(user.getUserId());

        String name = request.getDeviceName() == null || request.getDeviceName().isBlank()
                ? "Unknown computer" : request.getDeviceName().strip();
        UserDevice device = devices.save(UserDevice.builder()
                .userId(user.getUserId())
                .publicKey(request.getPublicKey())
                .name(name.length() > 64 ? name.substring(0, 64) : name)
                .remembered(request.isRemember())
                .lastSeenAt(LocalDateTime.now())
                .build());
        return sessions.open(user.getUserId(), device.getDeviceId());
    }

    /** @return the token of the new session, empty when the key isn't a signed-in device */
    @Transactional
    public Optional<String> resume(DeviceSessionRequest request) {
        requireProof(request.getPublicKey(), request.getNonce(), request.getSignature());
        return devices.findByPublicKey(request.getPublicKey())
                .filter(device -> userRepository.findById(device.getUserId())
                        .map(User::isEmailVerified)
                        .orElse(false))
                .map(device -> {
                    device.setLastSeenAt(LocalDateTime.now());
                    return sessions.open(device.getUserId(), device.getDeviceId());
                });
    }

    @Transactional
    public void logout(DeviceSessionRequest request) {
        requireProof(request.getPublicKey(), request.getNonce(), request.getSignature());
        devices.findByPublicKey(request.getPublicKey())
                .ifPresent(device -> remove(device.getUserId(), device.getDeviceId()));
    }

    public List<UserDevice> list(UUID userId) {
        return devices.findByUserIdOrderByLastSeenAtDesc(userId);
    }

    /** Signs one device out, everywhere. Only the owner's devices can be removed. */
    @Transactional
    public void remove(UUID userId, UUID deviceId) {
        devices.findById(deviceId)
                .filter(device -> device.getUserId().equals(userId))
                .ifPresent(device -> {
                    drop(device);
                    log.info("Device {} of user {} removed", deviceId, userId);
                });
    }

    /** Signs every device of the account out. */
    @Transactional
    public void removeAll(UUID userId) {
        devices.deleteAll(devices.findByUserIdOrderByLastSeenAtDesc(userId));
        events.publishEvent(new UserSignedOutEvent(userId, null, null));
    }

    /** Devices whose key died with the app, and the oldest ones beyond the limit. */
    private void forgetStale(UUID userId) {
        List<UserDevice> known = devices.findByUserIdOrderByLastSeenAtDesc(userId);
        int kept = 0;
        for (UserDevice device : known) {
            boolean gone = !device.isRemembered() && !sessions.isOpen(device.getDeviceId());
            if (gone || kept >= MAX_DEVICES_PER_USER - 1) {
                drop(device);
            } else {
                kept++;
            }
        }
    }

    /** Forgets a device; once committed, its sessions end here and on the installations. */
    private void drop(UserDevice device) {
        devices.delete(device);
        events.publishEvent(new UserSignedOutEvent(device.getUserId(), device.getDeviceId(), device.getPublicKey()));
    }

    /** The caller holds the private half of the key: it signed a nonce of ours with it. */
    private void requireProof(String publicKey, String nonce, String signature) {
        if (!challenges.consume(nonce)) {
            throw new BadCredentialsException("Unknown or used challenge");
        }
        try {
            if (publicKey == null || publicKey.length() > 100) {
                throw new BadCredentialsException("Invalid public key");
            }
            PublicKey key = KeyFactory.getInstance("Ed25519")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(publicKey)));
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(key);
            // The app builds the same text, see its HubAuth.
            verifier.update(String.join("\n", "komm-hub-login-v1", nonce, publicKey)
                    .getBytes(StandardCharsets.UTF_8));
            if (!verifier.verify(Base64.getDecoder().decode(signature))) {
                throw new BadCredentialsException("Bad signature");
            }
        } catch (GeneralSecurityException | IllegalArgumentException | NullPointerException e) {
            throw new BadCredentialsException("Bad signature");
        }
    }
}
