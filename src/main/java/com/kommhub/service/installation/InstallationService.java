package com.kommhub.service.installation;

import com.kommhub.model.db.Installation;
import com.kommhub.model.db.InstallationStatusEvent;
import com.kommhub.model.dto.request.CreateInstallationRequest;
import com.kommhub.model.dto.request.InstallationValidationRequest;
import com.kommhub.model.dto.response.ErrorResponse;
import com.kommhub.model.dto.response.InstallationValidationResponse;
import com.kommhub.repository.InstallationRepository;
import com.kommhub.security.JwtUtil;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.x500.RDN;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.asn1.x500.style.IETFUtils;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.io.StringReader;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class InstallationService {

    private final InstallationRepository installationRepository;
    private final JwtUtil jwtUtil;
    private final InstallationStatusEventService statusEventService;

    public ResponseEntity<?> createInstallation(CreateInstallationRequest request, UUID userId) {
        ResponseEntity<?> csrValidation = validateCsr(request, userId);
        if (csrValidation != null) return csrValidation;

        String publicAddress = null;
        if (request.getPublicAddress() != null && !request.getPublicAddress().isBlank()) {
            publicAddress = PublicAddressValidator.validate(request.getPublicAddress());
            if (publicAddress == null) {
                return ErrorResponse.of(HttpStatus.BAD_REQUEST,
                        "Public address must be a host name like example.com (no http://, port or path)");
            }
        }

        String setupToken = generateSetupToken();

        log.debug("Setup Token: {}", setupToken);

        Installation installation = Installation.builder()
                .installationName(request.getInstallationName())
                .ownerId(userId)
                .publicAddress(publicAddress)
                .port(request.getInstallationPort())
                .tcpPort(request.getTcpPort())
                .mediaPort(request.getMediaPort())
                .status(Installation.InstallationStatus.NOT_VERIFIED)
                .setupToken(setupToken)
                .csr(request.getInstallationCsr())
                .build();

        UUID id = installationRepository.save(installation).getInstallationId();
        return ResponseEntity.status(HttpStatus.CREATED).body(id);
    }

    @Transactional
    public InstallationValidationResponse validateAndIssue(InstallationValidationRequest req, String ipAddress) {

        Installation installation = installationRepository
                .findBySetupToken(req.getSetupToken())
                .orElseThrow(() -> new SetupCodeRejectedException(SetupCodeRejectedException.INVALID,
                        "This verification code is not valid, or it was already used. Copy it again from the Komm client "
                                + "(installation card, \"Get Verification Code\"). A code works once: if this installation "
                                + "was already set up, create a new installation instead."));

        if (installation.getStatus() != Installation.InstallationStatus.NOT_VERIFIED) {
            throw new SetupCodeRejectedException(SetupCodeRejectedException.ALREADY_VERIFIED,
                    "This installation was already verified. Create a new installation in the Komm client.");
        }

        String signedCertPem = jwtUtil.signCsr(req.getCsr(), installation.getInstallationId());

        // Mutate the managed entity - no save() needed inside @Transactional,
        // but explicit save() is fine too
        installation.setCsr(req.getCsr());
        installation.setCertificate(signedCertPem);
        installation.setCertificateIssuedAt(LocalDateTime.now());
        String playerAddress = effectiveAddress(installation, ipAddress);
        installation.setIpAddress(playerAddress);
        installation.setSetupToken(null);
        Installation.InstallationStatus previousStatus = installation.getStatus();
        installation.setStatus(Installation.InstallationStatus.OFFLINE);

        installationRepository.save(installation);
        statusEventService.recordTransition(installation.getInstallationId(), previousStatus,
                Installation.InstallationStatus.OFFLINE, InstallationStatusEvent.Reason.VALIDATED);

        log.info("Installation verified and certificate issued: {} @ {}",
                installation.getInstallationId(), ipAddress);

        return InstallationValidationResponse.builder()
                .certificate(signedCertPem)
                .hubPublicKey(jwtUtil.getPublicKeyAsPem())
                .installationId(installation.getInstallationId())
                .installationName(installation.getInstallationName())
                .ownerId(installation.getOwnerId())
                .publicAddress(playerAddress)
                .port(installation.getPort())
                .tcpPort(installation.getTcpPort())
                .mediaPort(installation.getMediaPort())
                .build();
    }

    private ResponseEntity<?> validateCsr(CreateInstallationRequest request, UUID userId) {
        try {
            PKCS10CertificationRequest csr = parseCsr(request.getInstallationCsr());
            if (csr == null) return ErrorResponse.of(HttpStatus.BAD_REQUEST, "PEM does not contain a CSR");

            JcaPKCS10CertificationRequest jcaCsr = new JcaPKCS10CertificationRequest(csr).setProvider("BC");

            if (!jcaCsr.isSignatureValid(
                    new JcaContentVerifierProviderBuilder().setProvider("BC").build(jcaCsr.getPublicKey())))
                return ErrorResponse.of(HttpStatus.BAD_REQUEST, "CSR signature is invalid");

            X500Name subject = csr.getSubject();
            String cn = extractRdn(subject, BCStyle.CN);
            String ou = extractRdn(subject, BCStyle.OU);
            String o = extractRdn(subject, BCStyle.O);

            if (cn == null || !cn.equals(request.getInstallationName().trim()))
                return ErrorResponse.of(HttpStatus.BAD_REQUEST, "CSR CN does not match installation name");

            if (!"KommInstallation".equals(o))
                return ErrorResponse.of(HttpStatus.BAD_REQUEST, "CSR O field is invalid");

            if (ou == null || !ou.equals(userId.toString()))
                return ErrorResponse.of(HttpStatus.BAD_REQUEST, "CSR OU does not match authenticated user");

            PublicKey publicKey = jcaCsr.getPublicKey();
            if (!(publicKey instanceof ECPublicKey ecKey))
                return ErrorResponse.of(HttpStatus.BAD_REQUEST, "CSR public key must be EC");

            if (ecKey.getParams().getOrder().bitLength() != 384)
                return ErrorResponse.of(HttpStatus.BAD_REQUEST, "CSR public key must be P-384");

            return null;

        } catch (Exception e) {
            return ErrorResponse.of(HttpStatus.BAD_REQUEST, "CSR validation failed: " + e.getMessage());
        }
    }

    private PKCS10CertificationRequest parseCsr(String pem) {
        try (PEMParser parser = new PEMParser(new StringReader(pem))) {
            Object obj = parser.readObject();
            return obj instanceof PKCS10CertificationRequest csr ? csr : null;
        } catch (Exception e) {
            return null;
        }
    }

    private String extractRdn(X500Name name, ASN1ObjectIdentifier oid) {
        RDN[] rdns = name.getRDNs(oid);
        return rdns.length == 0 ? null : IETFUtils.valueToString(rdns[0].getFirst().getValue());
    }

    /**
     * What players should connect to: the owner's chosen public address if there is one,
     * otherwise the IP the hub detected for the installation.
     */
    public String effectiveAddress(Installation installation, String detectedIp) {
        String publicAddress = installation.getPublicAddress();
        return publicAddress != null && !publicAddress.isBlank()
                ? publicAddress
                : resolveEffectiveIp(detectedIp);
    }

    public String resolveEffectiveIp(String ipAddress) {
        if ("127.0.0.1".equals(ipAddress) || "::1".equals(ipAddress) || "0:0:0:0:0:0:0:1".equals(ipAddress)) {
            try (DatagramSocket socket = new DatagramSocket()) {
                socket.connect(InetAddress.getByName("8.8.8.8"), 80);
                String outboundIp = socket.getLocalAddress().getHostAddress();
                log.info("Installation registered from loopback - substituting hub outbound IP: {}", outboundIp);
                return outboundIp;
            } catch (Exception e) {
                log.warn("Could not determine hub outbound IP, keeping loopback address", e);
            }
        }
        return ipAddress;
    }

    private String generateSetupToken() {
        byte[] bytes = new byte[64];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}