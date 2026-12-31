package com.example.medcare.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Immutable, append-only audit log for stock changes and prescription review decisions.
 * Passwords, hashes, JWTs, and reset tokens must never be stored here.
 */
@Entity
@Table(
        name = "audit_logs",
        indexes = {
                @Index(name = "idx_audit_created_at", columnList = "createdAt"),
                @Index(name = "idx_audit_action", columnList = "action"),
                @Index(name = "idx_audit_entity", columnList = "entityType, entityId")
        }
)
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40, updatable = false)
    private AuditAction action;

    @Column(nullable = false, length = 40, updatable = false)
    private String entityType;

    @Column(nullable = false, updatable = false)
    private Long entityId;

    @Column(nullable = false, length = 180, updatable = false)
    private String entityName;

    @Column(updatable = false)
    private Long actorUserId;

    @Column(nullable = false, length = 120, updatable = false)
    private String actorName;

    @Column(nullable = false, length = 160, updatable = false)
    private String actorEmail;

    @Column(nullable = false, length = 30, updatable = false)
    private String actorRole;

    @Column(length = 120, updatable = false)
    private String previousValue;

    @Column(length = 120, updatable = false)
    private String newValue;

    @Column(updatable = false)
    private Integer delta;

    @Column(length = 600, updatable = false)
    private String details;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
