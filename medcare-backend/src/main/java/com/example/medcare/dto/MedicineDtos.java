package com.example.medcare.dto;

import com.example.medcare.entity.Medicine;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class MedicineDtos {
    private MedicineDtos() {}

    public record MedicineRequest(
            @NotBlank(message = "Medicine name is required")
            @Size(max = 160)
            String name,

            @Size(max = 200)
            String activeSalt,

            @Size(max = 300)
            String ingredient,

            @Size(max = 120)
            String strength,

            @NotBlank(message = "Manufacturer is required")
            @Size(max = 140)
            String manufacturer,

            @NotBlank(message = "Category is required")
            @Size(max = 80)
            String category,

            @NotBlank(message = "Dosage form is required")
            @Size(max = 80)
            String dosageForm,

            @Size(max = 1000)
            String description,

            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be positive")
            BigDecimal price,

            @NotNull(message = "Stock quantity is required")
            @Min(value = 0, message = "Stock quantity cannot be negative")
            Integer stockQuantity,

            Boolean rxRequired,

            Boolean prescriptionRequired,

            @NotBlank(message = "Batch number is required")
            @Size(max = 60)
            String batchNumber,

            @NotNull(message = "Expiry date is required")
            LocalDate expiryDate,

            String imageUrl,
            Boolean active
    ) {
        public boolean resolvePrescriptionRequired() {
            if (prescriptionRequired != null) {
                return prescriptionRequired;
            }
            return Boolean.TRUE.equals(rxRequired);
        }
    }

    public record MedicineResponse(
            Long id,
            String name,
            String activeSalt,
            String ingredient,
            String strength,
            String manufacturer,
            String category,
            String dosageForm,
            String description,
            BigDecimal price,
            Integer stockQuantity,
            boolean rxRequired,
            boolean prescriptionRequired,
            String batchNumber,
            LocalDate expiryDate,
            String imageUrl,
            boolean active,
            Long pharmacyId,
            String pharmacyName
    ) {
        public static MedicineResponse from(Medicine m) {
            return new MedicineResponse(
                    m.getId(),
                    m.getName(),
                    m.getActiveSalt(),
                    m.getIngredient(),
                    m.getStrength(),
                    m.getManufacturer(),
                    m.getCategory(),
                    m.getDosageForm(),
                    m.getDescription(),
                    m.getPrice(),
                    m.getStockQuantity(),
                    m.isRxRequired(),
                    m.isRxRequired(),
                    m.getBatchNumber(),
                    m.getExpiryDate(),
                    m.getImageUrl(),
                    m.isActive(),
                    m.getPharmacy() != null ? m.getPharmacy().getId() : null,
                    m.getPharmacy() != null ? m.getPharmacy().getName() : null
            );
        }
    }

    public record SubstituteResponse(
            MedicineResponse original,
            String activeSalt,
            String ingredient,
            String strength,
            String dosageForm,
            boolean requiresPharmacistApproval,
            String approvalNotice,
            List<MedicineResponse> substitutes
    ) {}

    public record MedicinePageResponse(
            List<MedicineResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean first,
            boolean last
    ) {}
}
