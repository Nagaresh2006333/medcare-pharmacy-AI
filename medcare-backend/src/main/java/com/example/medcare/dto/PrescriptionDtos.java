package com.example.medcare.dto;

import com.example.medcare.entity.Prescription;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class PrescriptionDtos {
    private PrescriptionDtos() {}

    public record PrescriptionResponse(
            Long id,
            Long userId,
            String userName,
            String userEmail,
            String originalFileName,
            String storedFileName,
            String fileUrl,
            String contentType,
            String aiExtractedSummary,
            boolean reviewed,
            boolean approved,
            String pharmacistNotes,
            Instant uploadedAt
    ) {
        public static PrescriptionResponse from(Prescription p) {
            return new PrescriptionResponse(
                    p.getId(),
                    p.getUser() != null ? p.getUser().getId() : null,
                    p.getUser() != null ? p.getUser().getName() : null,
                    p.getUser() != null ? p.getUser().getEmail() : null,
                    p.getOriginalFileName(),
                    p.getStoredFileName(),
                    "/api/prescriptions/" + p.getId() + "/file",
                    p.getContentType(),
                    p.getAiExtractedSummary(),
                    p.isReviewed(),
                    p.isApproved(),
                    p.getPharmacistNotes(),
                    p.getUploadedAt()
            );
        }
    }

    public record ReviewPrescriptionRequest(
            boolean approved,
            @Size(max = 1000)
            String pharmacistNotes
    ) {}

    public record ScannedMedicineItem(
            String name,
            String strength,
            String quantity,
            String dosage,
            String frequency,
            boolean rxRequired,
            boolean unclear
    ) {}

    public record PrescriptionScanResponse(
            PrescriptionResponse prescription,
            String mode,
            String doctorName,
            boolean hasUnclearValues,
            List<ScannedMedicineItem> extractedMedicines,
            List<MedicineDtos.MedicineResponse> matchedCatalogItems,
            String notes,
            String disclaimer
    ) {}
}
