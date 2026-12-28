package com.kommhub.controller;

import com.kommhub.model.dto.request.InstallationChallengeRequest;
import com.kommhub.model.dto.response.ErrorResponse;
import com.kommhub.websocket.security.InstallationChallenges;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Public: handing out a nonce proves nothing to anyone, signing it does. */
@RestController
@RequiredArgsConstructor
public class InstallationChallengeController {

    private final InstallationChallenges challenges;

    @PostMapping("/api/installations/challenge")
    public ResponseEntity<?> challenge(@RequestBody InstallationChallengeRequest request) {
        if (request.getInstallationId() == null) {
            return ErrorResponse.of(HttpStatus.BAD_REQUEST, "installationId is required");
        }
        return ResponseEntity.ok(Map.of("nonce", challenges.create(request.getInstallationId())));
    }
}
