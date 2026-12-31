package com.example.medcare.service;

import com.example.medcare.dto.AuditLogDtos;
import com.example.medcare.entity.AuditAction;
import com.example.medcare.entity.AuditLog;
import com.example.medcare.repository.AuditLogRepository;
import com.example.medcare.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.regex.Pattern;

/**
 * Append-only audit logging service for stock changes and prescription reviews.
 * Never records passwords, hashes, JWTs, API keys, or reset tokens.
 */
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private static final Pattern SENSITIVE_PATTERN = Pattern.compile(
            "(?i)(password|passwd|pwd|secret|token|jwt|bearer\\s+\\S+|authorization|api[_-]?key)\\s*[:=]?\\s*\\S*"
    );

    private final AuditLogRepository auditLogRepository;

    @Transactional
    public void recordStockChange(
            AuditAction action,
            Long medicineId,
            String medicineName,
            Integer previousStock,
            Integer newStock,
            String details) {
        ActorInfo actor = resolveCurrentActor();
        Integer delta = null;
        if (previousStock != null && newStock != null) {
            delta = newStock - previousStock;
        }

        AuditLog entry = AuditLog.builder()
                .action(action)
                .entityType("MEDICINE")
                .entityId(medicineId)
                .entityName(truncate(medicineName, 180))
                .actorUserId(actor.userId())
                .actorName(truncate(actor.name(), 120))
                .actorEmail(truncate(actor.email(), 160))
                .actorRole(truncate(actor.role(), 30))
                .previousValue(previousStock == null ? "—" : String.valueOf(previousStock))
                .newValue(newStock == null ? "—" : String.valueOf(newStock))
                .delta(delta)
                .details(sanitizeDetails(details))
                .createdAt(Instant.now())
                .build();

        auditLogRepository.save(entry);
    }

    @Transactional
    public void recordPrescriptionReview(
            Long prescriptionId,
            String prescriptionLabel,
            String previousState,
            boolean approved,
            String pharmacistNotes) {
        ActorInfo actor = resolveCurrentActor();
        AuditAction action = approved ? AuditAction.PRESCRIPTION_APPROVED : AuditAction.PRESCRIPTION_REJECTED;
        String newState = approved ? "APPROVED" : "REJECTED";
        String detailText = (pharmacistNotes == null || pharmacistNotes.isBlank())
                ? "Prescription " + newState.toLowerCase() + " by pharmacist"
                : "Decision: " + newState + " | Notes: " + pharmacistNotes.trim();

        AuditLog entry = AuditLog.builder()
                .action(action)
                .entityType("PRESCRIPTION")
                .entityId(prescriptionId)
                .entityName(truncate(prescriptionLabel, 180))
                .actorUserId(actor.userId())
                .actorName(truncate(actor.name(), 120))
                .actorEmail(truncate(actor.email(), 160))
                .actorRole(truncate(actor.role(), 30))
                .previousValue(truncate(previousState, 120))
                .newValue(newState)
                .delta(null)
                .details(sanitizeDetails(detailText))
                .createdAt(Instant.now())
                .build();

        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public AuditLogDtos.AuditLogPageResponse search(
            AuditAction action,
            String entityType,
            String query,
            int page,
            int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        var pageable = PageRequest.of(safePage, safeSize, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        var result = auditLogRepository.search(action, blankToNull(entityType), blankToNull(query), pageable);

        return new AuditLogDtos.AuditLogPageResponse(
                result.getContent().stream().map(AuditLogDtos.AuditLogResponse::from).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isFirst(),
                result.isLast()
        );
    }

    private ActorInfo resolveCurrentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof CustomUserDetails principal) {
            String role = principal.getRole() != null ? principal.getRole().name() : "UNKNOWN";
            String name = principal.getName() != null && !principal.getName().isBlank()
                    ? principal.getName()
                    : principal.getUsername();
            return new ActorInfo(principal.getId(), name, principal.getUsername(), role);
        }
        return new ActorInfo(null, "System", "system@medcare.local", "SYSTEM");
    }

    /**
     * Strips any accidental secret-like values (passwords, tokens, API keys, bearer headers)
     * before persisting free-text audit details.
     */
    static String sanitizeDetails(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String sanitized = SENSITIVE_PATTERN.matcher(raw.trim()).replaceAll("[REDACTED]");
        return truncate(sanitized, 600);
    }

    private static String truncate(String val, int maxLen) {
        if (val == null) return "—";
        String trimmed = val.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen);
    }

    private String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val.trim();
    }

    private record ActorInfo(Long userId, String name, String email, String role) {}
}
