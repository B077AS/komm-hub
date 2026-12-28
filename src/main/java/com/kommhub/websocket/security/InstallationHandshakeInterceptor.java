package com.kommhub.websocket.security;

import com.kommhub.model.db.Installation;
import com.kommhub.repository.InstallationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.openssl.PEMParser;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.io.StringReader;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

/**
 * Lets an installation in when it signs a nonce of ours with the private key of the certificate on record. There is
 * no token: nothing it sends can be used a second time, and nothing else it signs looks like this.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InstallationHandshakeInterceptor implements HandshakeInterceptor {

    private final InstallationRepository installationRepository;
    private final InstallationChallenges challenges;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request,
                                   ServerHttpResponse response,
                                   WebSocketHandler wsHandler,
                                   Map<String, Object> attributes) {

        UUID installationId = parseUuid(request.getHeaders().getFirst("X-Installation-Id"));
        String nonce = request.getHeaders().getFirst("X-Challenge");
        String signature = request.getHeaders().getFirst("X-Signature");
        if (installationId == null || nonce == null || signature == null) {
            log.warn("WS upgrade rejected - incomplete installation login");
            return false;
        }
        if (!challenges.consume(nonce, installationId)) {
            log.warn("WS upgrade rejected - unknown or expired challenge for {}", installationId);
            return false;
        }

        Installation installation = installationRepository.findById(installationId).orElse(null);
        if (installation == null) {
            log.warn("WS upgrade rejected - unknown installationId: {}", installationId);
            return false;
        }
        if (installation.getStatus() == Installation.InstallationStatus.NOT_VERIFIED
                || installation.getCertificate() == null) {
            log.warn("WS upgrade rejected - installation not verified: {}", installationId);
            return false;
        }
        if (Boolean.TRUE.equals(installation.getCertificateRevoked())) {
            log.warn("WS upgrade rejected - certificate revoked: {}", installationId);
            return false;
        }
        if (!signatureMatches(installation, nonce, signature)) {
            log.warn("WS upgrade rejected - bad signature for {}", installationId);
            return false;
        }

        attributes.put("installationId", installationId);
        attributes.put("clientIpAddress", extractIpAddress(request));
        attributes.put("tlsEnabled",
                Boolean.parseBoolean(request.getHeaders().getFirst("X-Tls-Enabled")));
        attributes.put("osInfo", request.getHeaders().getFirst("X-Os-Info"));
        attributes.put("serverVersion", request.getHeaders().getFirst("X-Server-Version"));
        log.debug("WS handshake accepted for installationId={}", installationId);
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {}

    /** Checked against the certificate we stored at activation, never one the caller presents. */
    private boolean signatureMatches(Installation installation, String nonce, String signature) {
        try (PEMParser parser = new PEMParser(new StringReader(installation.getCertificate()))) {
            X509Certificate certificate = new JcaX509CertificateConverter()
                    .getCertificate((X509CertificateHolder) parser.readObject());
            certificate.checkValidity();

            Signature verifier = Signature.getInstance("SHA384withECDSA");
            verifier.initVerify(certificate.getPublicKey());
            // The installation builds the same text, see its InstallationSigner.
            verifier.update(String.join("\n", "komm-server-auth-v1",
                    installation.getInstallationId().toString(), nonce).getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(signature));
        } catch (Exception e) {
            log.warn("Could not check the signature of {}: {}", installation.getInstallationId(), e.getMessage());
            return false;
        }
    }

    private static UUID parseUuid(String value) {
        try {
            return value == null ? null : UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The proxy's forwarded address has already been applied by the container, see application.properties. */
    private String extractIpAddress(ServerHttpRequest request) {
        InetSocketAddress remoteAddress = request.getRemoteAddress();
        return remoteAddress != null ? remoteAddress.getAddress().getHostAddress() : null;
    }
}
