package com.example.medcare.service;

import com.example.medcare.dto.OrderDtos;
import com.example.medcare.entity.*;
import com.example.medcare.exception.BadRequestException;
import com.example.medcare.exception.ResourceNotFoundException;
import com.example.medcare.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final CartItemRepository cartItemRepository;
    private final AddressRepository addressRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final MedicineRepository medicineRepository;
    private final UserRepository userRepository;
    private final InteractionCheckService interactionCheckService;
    private final AuditLogService auditLogService;

    @Transactional
    public OrderDtos.OrderResponse placeOrder(Long userId, OrderDtos.PlaceOrderRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        List<CartItem> cartItems = cartItemRepository.findByUserIdOrderByIdAsc(userId);
        if (cartItems.isEmpty()) {
            throw new BadRequestException("Your cart is empty");
        }

        Address address = addressRepository.findByIdAndUserId(req.addressId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Delivery address not found"));

        boolean requiresRx = cartItems.stream().anyMatch(ci -> ci.getMedicine().isRxRequired());
        boolean requiresSubstitution = cartItems.stream().anyMatch(ci -> ci.getSubstitutedFromMedicineId() != null);

        // Check order medicines (+ user's pending/confirmed orders) against admin-verified interaction table
        var interactionCheck = interactionCheckService.checkMedicinesAndActiveOrders(
                userId,
                cartItems.stream().map(cartItem -> cartItem.getMedicine()).toList()
        );
        boolean requiresInteractionReview = interactionCheck.requiresPharmacistReview();
        String interactionSummary = interactionCheck.hasMatches()
                ? interactionCheck.matches().stream()
                        .map(m -> m.severity() + ": " + m.ingredientA() + " + " + m.ingredientB() + " (" + m.source() + ")")
                        .collect(java.util.stream.Collectors.joining(" | "))
                : null;
        if (interactionSummary != null && interactionSummary.length() > 990) {
            interactionSummary = interactionSummary.substring(0, 990);
        }
        Prescription prescription = null;
        if (req.prescriptionId() != null) {
            prescription = prescriptionRepository.findByIdAndUserId(req.prescriptionId(), userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Prescription not found"));
        }

        if (requiresRx && prescription == null) {
            throw new BadRequestException(
                    "One or more items in your cart require a valid prescription. Please upload or select one."
            );
        }

        Order order = Order.builder()
                .user(user)
                .address(address)
                .prescription(prescription)
                .status(OrderStatus.PLACED)
                .requiresRxApproval(requiresRx)
                .requiresSubstitutionApproval(requiresSubstitution)
                .substitutionReviewed(false)
                .substitutionApproved(false)
                .requiresInteractionReview(requiresInteractionReview)
                .interactionReviewed(false)
                .interactionApproved(false)
                .interactionSummary(interactionSummary)
                .paymentMethod((req.paymentMethod() == null || req.paymentMethod().isBlank())
                        ? "COD" : req.paymentMethod().trim().toUpperCase())
                .totalAmount(BigDecimal.ZERO)
                .build();

        // Lock medicine rows and deduct atomically in ascending ID order to prevent deadlocks,
        // stale L1 cache reads, and negative stock under simultaneous orders.
        List<CartItem> sortedCartItems = cartItems.stream()
                .sorted(java.util.Comparator.comparing(ci -> ci.getMedicine().getId()))
                .toList();

        // Snapshot medicine IDs/quantities/prices before bulk atomic UPDATE clears persistence context
        record PendingLine(Long medId, String medName, boolean active, int qty, BigDecimal price,
                           Long subFromId, String subFromName) {}
        List<PendingLine> lines = new java.util.ArrayList<>();
        for (CartItem ci : sortedCartItems) {
            if (ci.getQuantity() == null || ci.getQuantity() <= 0) {
                throw new BadRequestException("Invalid item quantity");
            }
            Medicine m = ci.getMedicine();
            lines.add(new PendingLine(
                    m.getId(), m.getName(), m.isActive(), ci.getQuantity(), m.getPrice(),
                    ci.getSubstitutedFromMedicineId(), ci.getSubstitutedFromMedicineName()
            ));
        }

        // First perform atomic conditional DB updates (row-locked by DB engine, immune to L1 cache)
        for (PendingLine line : lines) {
            if (!line.active()) {
                throw new BadRequestException(line.medName() + " is no longer available");
            }
            int updatedRows = medicineRepository.deductStockAtomically(line.medId(), line.qty());
            if (updatedRows == 0) {
                throw new BadRequestException("Insufficient stock for " + line.medName()
                        + " (it may have just been purchased by another user)");
            }
        }

        // Re-fetch managed references after atomic updates so Order/OrderItems persist cleanly
        User managedUser = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Address managedAddress = addressRepository.findByIdAndUserId(req.addressId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Delivery address not found"));
        Prescription managedRx = prescription != null
                ? prescriptionRepository.findByIdAndUserId(prescription.getId(), userId).orElse(null)
                : null;

        order.setUser(managedUser);
        order.setAddress(managedAddress);
        order.setPrescription(managedRx);

        BigDecimal total = BigDecimal.ZERO;
        record DeductedAudit(Long medId, String medName, int prevStock, int newStock, int qty) {}
        List<DeductedAudit> deductedAudits = new java.util.ArrayList<>();
        for (PendingLine line : lines) {
            Medicine medRef = medicineRepository.findByIdForUpdate(line.medId())
                    .orElseThrow(() -> new ResourceNotFoundException("Medicine not found"));
            // Snapshot the unit price from the locked DB row at order placement time
            BigDecimal lockedUnitPrice = medRef.getPrice();
            int afterStock = medRef.getStockQuantity();
            deductedAudits.add(new DeductedAudit(
                    medRef.getId(), medRef.getName(), afterStock + line.qty(), afterStock, line.qty()));
            OrderItem oi = OrderItem.builder()
                    .order(order)
                    .medicine(medRef)
                    .quantity(line.qty())
                    .unitPrice(lockedUnitPrice)
                    .substitutedFromMedicineId(line.subFromId())
                    .substitutedFromMedicineName(line.subFromName())
                    .build();
            order.getItems().add(oi);
            total = total.add(lockedUnitPrice.multiply(BigDecimal.valueOf(line.qty())));
        }

        order.setTotalAmount(total);
        Order saved = orderRepository.save(order);

        for (DeductedAudit da : deductedAudits) {
            auditLogService.recordStockChange(
                    AuditAction.STOCK_DEDUCTED_ORDER,
                    da.medId(),
                    da.medName(),
                    da.prevStock(),
                    da.newStock(),
                    "Stock deducted for Order #" + saved.getId() + " (qty " + da.qty() + ")"
            );
        }

        // Clear cart after successful order placement
        cartItemRepository.deleteByUserId(userId);

        return OrderDtos.OrderResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<OrderDtos.OrderResponse> listMyOrders(Long userId) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(OrderDtos.OrderResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderDtos.OrderResponse getOrderForUser(Long userId, Long orderId, boolean isAdmin) {
        Order order = isAdmin
                ? orderRepository.findById(orderId).orElseThrow(() -> new ResourceNotFoundException("Order not found"))
                : orderRepository.findByIdAndUserId(orderId, userId).orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        return OrderDtos.OrderResponse.from(order);
    }

    @Transactional
    public OrderDtos.OrderResponse cancelOrder(Long userId, Long orderId, boolean isAdmin) {
        Order order = isAdmin
                ? orderRepository.findByIdForUpdate(orderId).orElseThrow(() -> new ResourceNotFoundException("Order not found"))
                : orderRepository.findByIdAndUserIdForUpdate(orderId, userId).orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BadRequestException("Order is already cancelled");
        }
        if (order.getStatus() == OrderStatus.SHIPPED
                || order.getStatus() == OrderStatus.OUT_FOR_DELIVERY
                || order.getStatus() == OrderStatus.DELIVERED) {
            throw new BadRequestException("Orders that are shipped or delivered cannot be cancelled");
        }

        order.setStatus(OrderStatus.CANCELLED);
        order.setStockRestored(true);
        orderRepository.saveAndFlush(order);
        OrderDtos.OrderResponse response = OrderDtos.OrderResponse.from(order);
        restoreStockOnceWithoutSave(order);
        return response;
    }

    @Transactional(readOnly = true)
    public List<OrderDtos.OrderResponse> listAllAdmin() {
        return orderRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(OrderDtos.OrderResponse::from)
                .toList();
    }

    @Transactional
    public OrderDtos.OrderResponse updateStatus(Long orderId, OrderStatus newStatus) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        OrderStatus current = order.getStatus();
        if (current == OrderStatus.CANCELLED) {
            throw new BadRequestException("Cannot change status of a cancelled order");
        }
        if (current == OrderStatus.DELIVERED && newStatus != OrderStatus.DELIVERED) {
            throw new BadRequestException("Cannot change status of a delivered order");
        }

        if (newStatus == OrderStatus.CANCELLED) {
            order.setStatus(OrderStatus.CANCELLED);
            order.setStockRestored(true);
            orderRepository.saveAndFlush(order);
            OrderDtos.OrderResponse response = OrderDtos.OrderResponse.from(order);
            restoreStockOnceWithoutSave(order);
            return response;
        } else if (newStatus != OrderStatus.PLACED) {
            if (order.isRequiresRxApproval()) {
                Prescription rx = order.getPrescription();
                if (rx == null || !rx.isReviewed()) {
                    throw new BadRequestException(
                            "Order #" + orderId + " contains prescription medicine(s) and must stay pending (PLACED) "
                                    + "until a pharmacist approves or rejects its prescription."
                    );
                }
                if (!rx.isApproved()) {
                    throw new BadRequestException(
                            "Order #" + orderId + " cannot be advanced because its prescription was rejected by a pharmacist."
                    );
                }
            }
            if (order.isRequiresSubstitutionApproval()) {
                if (!order.isSubstitutionReviewed()) {
                    throw new BadRequestException(
                            "Order #" + orderId + " contains a medicine substitution and must stay pending (PLACED) "
                                    + "until a pharmacist approves or rejects the substitution."
                    );
                }
                if (!order.isSubstitutionApproved()) {
                    throw new BadRequestException(
                            "Order #" + orderId + " cannot be advanced because its substitution was rejected by a pharmacist."
                    );
                }
            }
            if (order.isRequiresInteractionReview()) {
                if (!order.isInteractionReviewed()) {
                    throw new BadRequestException(
                            "Order #" + orderId + " has a serious ingredient interaction match and must stay pending (PLACED) "
                                    + "until a pharmacist reviews it."
                    );
                }
                if (!order.isInteractionApproved()) {
                    throw new BadRequestException(
                            "Order #" + orderId + " cannot be advanced because the pharmacist rejected it after interaction review."
                    );
                }
            }
        }

        order.setStatus(newStatus);
        return OrderDtos.OrderResponse.from(orderRepository.save(order));
    }

    @Transactional
    public OrderDtos.OrderResponse reviewSubstitution(Long orderId, OrderDtos.ReviewSubstitutionRequest req) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (!order.isRequiresSubstitutionApproval()) {
            throw new BadRequestException("Order #" + orderId + " does not contain a substitution requiring review");
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BadRequestException("Cannot review substitution on a cancelled order");
        }

        order.setSubstitutionReviewed(true);
        order.setSubstitutionApproved(req.approved());
        order.setSubstitutionNotes(req.notes());

        if (!req.approved()) {
            order.setStatus(OrderStatus.CANCELLED);
            order.setStockRestored(true);
            orderRepository.saveAndFlush(order);
            OrderDtos.OrderResponse response = OrderDtos.OrderResponse.from(order);
            restoreStockOnceWithoutSave(order);
            return response;
        } else {
            advanceIfAllGatesApproved(order);
        }

        return OrderDtos.OrderResponse.from(orderRepository.saveAndFlush(order));
    }

    @Transactional
    public OrderDtos.OrderResponse reviewInteraction(Long orderId, OrderDtos.ReviewInteractionRequest req) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (!order.isRequiresInteractionReview()) {
            throw new BadRequestException("Order #" + orderId + " does not have a serious interaction flagged for review");
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BadRequestException("Cannot review interaction on a cancelled order");
        }

        order.setInteractionReviewed(true);
        order.setInteractionApproved(req.approved());
        order.setInteractionNotes(req.notes());

        if (!req.approved()) {
            order.setStatus(OrderStatus.CANCELLED);
            order.setStockRestored(true);
            orderRepository.saveAndFlush(order);
            OrderDtos.OrderResponse response = OrderDtos.OrderResponse.from(order);
            restoreStockOnceWithoutSave(order);
            return response;
        } else {
            advanceIfAllGatesApproved(order);
        }

        return OrderDtos.OrderResponse.from(orderRepository.saveAndFlush(order));
    }

    private void advanceIfAllGatesApproved(Order order) {
        if (order.getStatus() != OrderStatus.PLACED) {
            return;
        }
        boolean rxReady = !order.isRequiresRxApproval()
                || (order.getPrescription() != null && order.getPrescription().isReviewed() && order.getPrescription().isApproved());
        boolean subReady = !order.isRequiresSubstitutionApproval()
                || (order.isSubstitutionReviewed() && order.isSubstitutionApproved());
        boolean interactionReady = !order.isRequiresInteractionReview()
                || (order.isInteractionReviewed() && order.isInteractionApproved());
        if (rxReady && subReady && interactionReady) {
            order.setStatus(OrderStatus.CONFIRMED);
        }
    }

    /**
     * Restores stock for an order at most once using atomic DB updates in ascending
     * medicine-ID order to prevent deadlocks, stale L1 reads, and double restocking.
     */
    /**
     * Restores stock for an order at most once using atomic DB updates in ascending
     * medicine-ID order to prevent deadlocks, stale L1 reads, and double restocking.
     */
    @Transactional
    public void restoreStockOnce(Order order) {
        if (order.isStockRestored()) {
            return;
        }
        order.setStockRestored(true);
        orderRepository.saveAndFlush(order);
        restoreStockLines(order);
    }

    private void restoreStockOnceWithoutSave(Order order) {
        restoreStockLines(order);
    }

    private void restoreStockLines(Order order) {
        Long orderId = order.getId();
        record RestoreLine(Long medId, String medName, int qty) {}
        List<RestoreLine> lines = order.getItems().stream()
                .sorted(java.util.Comparator.comparing(oi -> oi.getMedicine().getId()))
                .map(oi -> new RestoreLine(
                        oi.getMedicine().getId(),
                        oi.getMedicine().getName(),
                        oi.getQuantity()
                ))
                .toList();
        for (RestoreLine line : lines) {
            int updated = medicineRepository.addStockAtomically(line.medId(), line.qty());
            if (updated > 0) {
                Integer newStock = medicineRepository.findStockQuantityById(line.medId()).orElse(null);
                Integer prevStock = newStock != null ? (newStock - line.qty()) : null;
                auditLogService.recordStockChange(
                        AuditAction.STOCK_RESTORED_CANCEL,
                        line.medId(),
                        line.medName(),
                        prevStock,
                        newStock,
                        "Stock restored after Order #" + orderId + " was cancelled or rejected (qty +" + line.qty() + ")"
                );
            }
        }
    }
}
