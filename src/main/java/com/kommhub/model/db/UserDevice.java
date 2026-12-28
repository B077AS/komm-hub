package com.kommhub.model.db;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.UUID;

/** A computer signed in to an account: the public half of the key it logs in with. */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "user_devices", indexes = @Index(name = "idx_ud_user_id", columnList = "user_id"))
public class UserDevice {

    @Id
    @UuidGenerator
    @Column(name = "device_id", nullable = false, updatable = false, length = 36)
    private UUID deviceId;

    @Column(name = "user_id", nullable = false, length = 36)
    private UUID userId;

    /** Base64 of the X.509-encoded Ed25519 public key. */
    @Column(name = "public_key", nullable = false, unique = true, length = 100)
    private String publicKey;

    @Column(name = "name", length = 64)
    private String name;

    /** False when the app keeps the key in memory only ("keep me signed in" was off). */
    @Column(name = "remembered", nullable = false)
    private boolean remembered;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt;
}
