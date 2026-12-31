package com.example.medcare.dto;

import java.util.List;

public final class AiDtos {
    private AiDtos() {}

    public record AiStatusResponse(
            String mode,
            String model,
            boolean geminiConfigured,
            String message
    ) {}

    public record SafetyCheckRequest(
            List<Long> medicineIds
    ) {}

    public record SafetyAlert(
            String severity,
            String type,
            String title,
            String message,
            List<String> involvedMedicines
    ) {}

    public record SafetyCheckResponse(
            boolean hasWarnings,
            String mode,
            List<SafetyAlert> alerts,
            String aiSummary,
            String disclaimer
    ) {}
}
