package com.example.medcare.dto;

import com.example.medcare.entity.Order;
import com.example.medcare.entity.OrderItem;
import com.example.medcare.entity.OrderStatus;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {
    private OrderDtos() {}

    public record PlaceOrderRequest(
            @NotNull(message = "Delivery address is required")
            Long addressId,
            Long prescriptionId,
            String paymentMethod
    ) {}

    public record UpdateOrderStatusRequest(
            @NotNull(message = "Order status is required")
            OrderStatus status
    ) {}

    public record ReviewSubstitutionRequest(
            boolean approved,
            String notes
    ) {}

    public record ReviewInteractionRequest(
            boolean approved,
            String notes
    ) {}

    public record IngredientOverlapWarning(
            String ingredient,
            List<String> cartMedicines,
            Long existingOrderId,
            OrderStatus existingOrderStatus,
            List<String> existingOrderMedicines,
            String message
    ) {}

    public record IngredientOverlapResponse(
            boolean hasOverlap,
            List<IngredientOverlapWarning> warnings
    ) {}

    public record OrderItemResponse(
            Long id,
            Long medicineId,
            String medicineName,
            String activeSalt,
            boolean rxRequired,
            Integer quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal,
            Long substitutedFromMedicineId,
            String substitutedFromMedicineName
    ) {
        public static OrderItemResponse from(OrderItem item) {
            BigDecimal line = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            return new OrderItemResponse(
                    item.getId(),
                    item.getMedicine().getId(),
                    item.getMedicine().getName(),
                    item.getMedicine().getActiveSalt(),
                    item.getMedicine().isRxRequired(),
                    item.getQuantity(),
                    item.getUnitPrice(),
                    line,
                    item.getSubstitutedFromMedicineId(),
                    item.getSubstitutedFromMedicineName()
            );
        }
    }

    public record OrderResponse(
            Long id,
            Long userId,
            String userName,
            String userEmail,
            AddressDtos.AddressResponse address,
            Long prescriptionId,
            Boolean prescriptionApproved,
            String prescriptionFileUrl,
            OrderStatus status,
            BigDecimal totalAmount,
            boolean requiresRxApproval,
            boolean requiresSubstitutionApproval,
            boolean substitutionReviewed,
            boolean substitutionApproved,
            String substitutionNotes,
            boolean requiresInteractionReview,
            boolean interactionReviewed,
            boolean interactionApproved,
            String interactionSummary,
            String interactionNotes,
            String paymentMethod,
            String paymentStatus,
            Instant createdAt,
            List<OrderItemResponse> items
    ) {
        public static OrderResponse from(Order order) {
            return new OrderResponse(
                    order.getId(),
                    order.getUser() != null ? order.getUser().getId() : null,
                    order.getUser() != null ? order.getUser().getName() : null,
                    order.getUser() != null ? order.getUser().getEmail() : null,
                    AddressDtos.AddressResponse.from(order.getAddress()),
                    order.getPrescription() != null ? order.getPrescription().getId() : null,
                    order.getPrescription() != null ? order.getPrescription().isApproved() : null,
                    order.getPrescription() != null ? "/api/prescriptions/" + order.getPrescription().getId() + "/file" : null,
                    order.getStatus(),
                    order.getTotalAmount(),
                    order.isRequiresRxApproval(),
                    order.isRequiresSubstitutionApproval(),
                    order.isSubstitutionReviewed(),
                    order.isSubstitutionApproved(),
                    order.getSubstitutionNotes(),
                    order.isRequiresInteractionReview(),
                    order.isInteractionReviewed(),
                    order.isInteractionApproved(),
                    order.getInteractionSummary(),
                    order.getInteractionNotes(),
                    order.getPaymentMethod(),
                    "UNPAID",
                    order.getCreatedAt(),
                    order.getItems().stream().map(OrderItemResponse::from).toList()
            );
        }
    }
}
