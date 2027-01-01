package com.example.medcare.dto;

import com.example.medcare.entity.Pharmacy;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class PharmacyDtos {
    private PharmacyDtos() {}

    public record PharmacySummary(
            Long id,
            String name,
            String licenseNumber,
            String city,
            String state,
            boolean approved,
            boolean active
    ) {
        public static PharmacySummary from(Pharmacy p) {
            if (p == null) return null;
            return new PharmacySummary(
                    p.getId(),
                    p.getName(),
                    p.getLicenseNumber(),
                    p.getCity(),
                    p.getState(),
                    p.isApproved(),
                    p.isActive()
            );
        }
    }

    public record PharmacyResponse(
            Long id,
            String name,
            String licenseNumber,
            String phone,
            String address,
            String city,
            String state,
            String pincode,
            boolean approved,
            boolean active,
            long medicineCount,
            long pharmacistCount,
            Instant createdAt
    ) {
        public static PharmacyResponse from(Pharmacy p, long medicineCount, long pharmacistCount) {
            return new PharmacyResponse(
                    p.getId(),
                    p.getName(),
                    p.getLicenseNumber(),
                    p.getPhone(),
                    p.getAddress(),
                    p.getCity(),
                    p.getState(),
                    p.getPincode(),
                    p.isApproved(),
                    p.isActive(),
                    medicineCount,
                    pharmacistCount,
                    p.getCreatedAt()
            );
        }
    }

    public record CreatePharmacyRequest(
            @NotBlank(message = "Pharmacy name is required")
            @Size(min = 2, max = 160)
            String name,

            @NotBlank(message = "License number is required")
            @Size(min = 3, max = 80)
            String licenseNumber,

            @Size(max = 20)
            String phone,

            @Size(max = 250)
            String address,

            @Size(max = 100)
            String city,

            @Size(max = 100)
            String state,

            @Size(max = 12)
            String pincode,

            Boolean approved,

            @NotBlank(message = "Pharmacist name is required")
            @Size(min = 2, max = 120)
            String pharmacistName,

            @NotBlank(message = "Pharmacist email is required")
            @Email(message = "Enter a valid pharmacist email")
            String pharmacistEmail,

            @NotBlank(message = "Pharmacist password is required")
            @Size(min = 8, max = 128, message = "Password must be at least 8 characters")
            @Pattern(
                    regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
                    message = "Password must contain letters and numbers"
            )
            String pharmacistPassword
    ) {}

    public record AddPharmacistRequest(
            @NotBlank(message = "Pharmacist name is required")
            @Size(min = 2, max = 120)
            String name,

            @NotBlank(message = "Pharmacist email is required")
            @Email(message = "Enter a valid email")
            String email,

            @NotBlank(message = "Password is required")
            @Size(min = 8, max = 128, message = "Password must be at least 8 characters")
            @Pattern(
                    regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
                    message = "Password must contain letters and numbers"
            )
            String password
    ) {}

    public record ApprovalRequest(
            boolean approved,
            Boolean active
    ) {}

    public record PharmacyDashboardResponse(
            PharmacySummary pharmacy,
            long totalMedicines,
            long lowStockCount,
            long expiringSoonCount,
            long totalOrders,
            long pendingRxReviews,
            List<MedicineDtos.MedicineResponse> lowStockAlerts,
            List<MedicineDtos.MedicineResponse> expiringSoonAlerts
    ) {}
}
