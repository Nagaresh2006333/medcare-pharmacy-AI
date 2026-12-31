package com.example.medcare.dto;

import com.example.medcare.entity.CartItem;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public final class CartDtos {
    private CartDtos() {}

    public record AddToCartRequest(
            @NotNull(message = "Medicine ID is required")
            Long medicineId,

            @NotNull(message = "Quantity is required")
            @Min(value = 1, message = "Quantity must be at least 1")
            Integer quantity,

            Long substitutedFromMedicineId
    ) {
        public AddToCartRequest(Long medicineId, Integer quantity) {
            this(medicineId, quantity, null);
        }
    }

    public record UpdateCartQuantityRequest(
            @NotNull(message = "Quantity is required")
            @Min(value = 1, message = "Quantity must be at least 1")
            Integer quantity
    ) {}

    public record CartItemResponse(
            Long id,
            MedicineDtos.MedicineResponse medicine,
            Integer quantity,
            BigDecimal lineTotal,
            Long substitutedFromMedicineId,
            String substitutedFromMedicineName
    ) {
        public static CartItemResponse from(CartItem item) {
            BigDecimal line = item.getMedicine().getPrice()
                    .multiply(BigDecimal.valueOf(item.getQuantity()));
            return new CartItemResponse(
                    item.getId(),
                    MedicineDtos.MedicineResponse.from(item.getMedicine()),
                    item.getQuantity(),
                    line,
                    item.getSubstitutedFromMedicineId(),
                    item.getSubstitutedFromMedicineName()
            );
        }
    }

    public record CartSummaryResponse(
            List<CartItemResponse> items,
            int totalItems,
            BigDecimal totalAmount,
            boolean requiresRxPrescription,
            boolean requiresSubstitutionApproval
    ) {}
}
