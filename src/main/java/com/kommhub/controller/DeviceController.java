package com.kommhub.controller;

import com.kommhub.model.dto.request.DeviceLoginRequest;
import com.kommhub.model.dto.request.DeviceSessionRequest;
import com.kommhub.model.dto.response.ErrorResponse;
import com.kommhub.model.dto.response.SuccessResponse;
import com.kommhub.service.auth.DeviceChallenges;
import com.kommhub.service.auth.DeviceService;
import com.kommhub.service.auth.LoginThrottle;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** How the app signs in. There are no refresh tokens: a new session is a new signed challenge. */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth/device")
public class DeviceController {

    private final DeviceService deviceService;
    private final DeviceChallenges challenges;

    @PostMapping("/challenge")
    public ResponseEntity<?> challenge() {
        return ResponseEntity.ok(Map.of("nonce", challenges.create()));
    }

    /** With the password: records the device and opens its first session. */
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody DeviceLoginRequest request) {
        try {
            return ResponseEntity.ok(Map.of("accessToken", deviceService.login(request)));
        } catch (DisabledException e) {
            return ErrorResponse.of(HttpStatus.FORBIDDEN,
                    "Email not verified. Please check your inbox for the verification code.");
        } catch (LoginThrottle.TooManyAttemptsException e) {
            return ErrorResponse.of(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
        } catch (BadCredentialsException e) {
            log.warn("Failed login attempt for username: {}", request.getUsername());
            return ErrorResponse.of(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
    }

    /** With the key of a device that is already signed in. */
    @PostMapping("/session")
    public ResponseEntity<?> session(@RequestBody DeviceSessionRequest request) {
        try {
            var token = deviceService.resume(request);
            if (token.isPresent()) {
                return ResponseEntity.ok(Map.of("accessToken", token.get()));
            }
            return ErrorResponse.of(HttpStatus.UNAUTHORIZED, "This device is not signed in");
        } catch (BadCredentialsException e) {
            log.warn("Rejected device session: {}", e.getMessage());
            return ErrorResponse.of(HttpStatus.BAD_REQUEST, "Could not prove the device key, try again");
        }
    }

    /** Signs this device out. Proven with its key, so it works after the session has already ended. */
    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestBody DeviceSessionRequest request) {
        try {
            deviceService.logout(request);
        } catch (BadCredentialsException e) {
            log.warn("Rejected device logout: {}", e.getMessage());
            return ErrorResponse.of(HttpStatus.BAD_REQUEST, "Could not sign out");
        }
        return SuccessResponse.of("Logged out");
    }
}
