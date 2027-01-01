package com.example.medcare.dto;

import com.example.medcare.entity.Role;
import com.example.medcare.entity.User;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class UserDtos {
    private UserDtos() {}

    public record UserResponse(
            Long id,
            String name,
            String email,
            Role role,
            PharmacyDtos.PharmacySummary pharmacy,
            Instant createdAt
    ) {
        public static UserResponse from(User user) {
            return new UserResponse(
                    user.getId(),
                    user.getName(),
                    user.getEmail(),
                    user.getRole(),
                    PharmacyDtos.PharmacySummary.from(user.getPharmacy()),
                    user.getCreatedAt()
            );
        }
    }

    public record UpdateProfileRequest(
            @NotBlank(message = "Name is required")
            @Size(min = 2, max = 120, message = "Name must be 2 to 120 characters")
            String name
    ) {}
}
