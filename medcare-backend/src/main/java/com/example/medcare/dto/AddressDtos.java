package com.example.medcare.dto;

import com.example.medcare.entity.Address;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AddressDtos {
    private AddressDtos() {}

    public record AddressRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120)
            String fullName,

            @NotBlank(message = "Phone number is required")
            @Pattern(regexp = "^\\d{10}$", message = "Phone number must be exactly 10 digits")
            String phone,

            @NotBlank(message = "Street address is required")
            @Size(min = 4, max = 255)
            String street,

            @NotBlank(message = "City is required")
            @Size(min = 2, max = 100)
            String city,

            @NotBlank(message = "State is required")
            @Size(min = 2, max = 100)
            String state,

            @NotBlank(message = "Pincode is required")
            @Pattern(regexp = "^\\d{6}$", message = "Pincode must be exactly 6 digits")
            String pincode
    ) {}

    public record AddressResponse(
            Long id,
            String fullName,
            String phone,
            String street,
            String city,
            String state,
            String pincode
    ) {
        public static AddressResponse from(Address a) {
            return new AddressResponse(
                    a.getId(),
                    a.getFullName(),
                    a.getPhone(),
                    a.getStreet(),
                    a.getCity(),
                    a.getState(),
                    a.getPincode()
            );
        }
    }
}
