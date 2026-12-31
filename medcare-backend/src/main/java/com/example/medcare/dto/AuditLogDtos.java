package com.example.medcare.dto;

import com.example.medcare.entity.AuditAction;
import com.example.medcare.entity.AuditLog;

import java.time.Instant;
import java.util.List;

public final class AuditLogDtos {
    private AuditLogDtos() {}

    public record AuditLogResponse(
            Long id,
            AuditAction action,
            String entityType,
            Long entityId,
            String entityName,
            Long actorUserId,
            String actorName,
            String actorEmail,
            String actorRole,
            String previousValue,
            String newValue,
            Integer delta,
            String details,
            Instant createdAt
    ) {
        public static AuditLogResponse from(AuditLog log) {
            return new AuditLogResponse(
                    log.getId(),
                    log.getAction(),
                    log.getEntityType(),
                    log.getEntityId(),
                    log.getEntityName(),
                    log.getActorUserId(),
                    log.getActorName(),
                    log.getActorEmail(),
                    log.getActorRole(),
                    log.getPreviousValue(),
                    log.getNewValue(),
                    log.getDelta(),
                    log.getDetails(),
                    log.getCreatedAt()
            );
        }
    }

    public record AuditLogPageResponse(
            List<AuditLogResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean first,
            boolean last
    ) {}
}
