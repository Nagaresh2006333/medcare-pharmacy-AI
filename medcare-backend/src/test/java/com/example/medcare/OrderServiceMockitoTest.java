package com.example.medcare;

import com.example.medcare.dto.AddressDtos;
import com.example.medcare.dto.InteractionDtos;
import com.example.medcare.dto.OrderDtos;
import com.example.medcare.entity.*;
import com.example.medcare.exception.BadRequestException;
import com.example.medcare.exception.ResourceNotFoundException;
import com.example.medcare.repository.*;
import com.example.medcare.service.AddressService;
import com.example.medcare.service.AuditLogService;
import com.example.medcare.service.InteractionCheckService;
import com.example.medcare.service.OrderService;
import com.example.medcare.service.PrescriptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceMockitoTest {

    @Mock private OrderRepository orderRepository;
    @Mock private CartItemRepository cartItemRepository;
    @Mock private AddressRepository addressRepository;
    @Mock private PrescriptionRepository prescriptionRepository;
    @Mock private MedicineRepository medicineRepository;
    @Mock private UserRepository userRepository;
    @Mock private InteractionCheckService interactionCheckService;
    @Mock private AuditLogService auditLogService;

    @InjectMocks private OrderService orderService;
    @InjectMocks private AddressService addressService;
    @InjectMocks private PrescriptionService prescriptionService;

    private User customer;
    private Address customerAddress;
    private Medicine otcMed;
    private Medicine rxMed;

    @BeforeEach
    void setUp() {
        customer = User.builder()
                .id(1L).name("Alice").email("alice@test.local").password("enc").role(Role.ROLE_USER)
                .build();
        customerAddress = Address.builder()
                .id(10L).fullName("Alice").phone("9876543210").street("1 Main St")
                .city("Bengaluru").state("Karnataka").pincode("560001").user(customer)
                .build();
        otcMed = Medicine.builder()
                .id(100L).name("Pacimol 650").activeSalt("Paracetamol 650mg").ingredient("Paracetamol")
                .strength("650mg").dosageForm("Tablet").manufacturer("Ipca").category("Pain & Fever")
                .price(new BigDecimal("21.00")).stockQuantity(10).rxRequired(false)
                .batchNumber("B1").expiryDate(LocalDate.now().plusMonths(12)).active(true)
                .build();
        rxMed = Medicine.builder()
                .id(200L).name("Azee 500").activeSalt("Azithromycin 500mg").ingredient("Azithromycin")
                .strength("500mg").dosageForm("Tablet").manufacturer("Cipla").category("Antibiotics")
                .price(new BigDecimal("96.00")).stockQuantity(5).rxRequired(true)
                .batchNumber("B2").expiryDate(LocalDate.now().plusMonths(12)).active(true)
                .build();
    }

    private InteractionDtos.InteractionCheckResponse noInteractionMatches() {
        return new InteractionDtos.InteractionCheckResponse(false, false, 0, List.of(), "No match does not mean safe");
    }

    // ---------- ORDERING TESTS ----------

    @Test
    void placeOrder_validOtcOrder_deductsStockCalculatesTotalAndClearsCart() {
        CartItem cartItem = CartItem.builder().id(1L).user(customer).medicine(otcMed).quantity(3).build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(cartItemRepository.findByUserIdOrderByIdAsc(1L)).thenReturn(List.of(cartItem));
        when(addressRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(customerAddress));
        when(interactionCheckService.checkMedicinesAndActiveOrders(eq(1L), anyList())).thenReturn(noInteractionMatches());
        when(medicineRepository.deductStockAtomically(100L, 3)).thenReturn(1);
        when(medicineRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(otcMed));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setId(501L);
            return o;
        });

        OrderDtos.OrderResponse res = orderService.placeOrder(
                1L, new OrderDtos.PlaceOrderRequest(10L, null, "cod"));

        assertThat(res.id()).isEqualTo(501L);
        assertThat(res.status()).isEqualTo(OrderStatus.PLACED);
        assertThat(res.paymentMethod()).isEqualTo("COD");
        assertThat(res.totalAmount()).isEqualByComparingTo("63.00");
        verify(medicineRepository).deductStockAtomically(100L, 3);
        verify(cartItemRepository).deleteByUserId(1L);
    }

    @Test
    void placeOrder_emptyCart_throwsBadRequest() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(cartItemRepository.findByUserIdOrderByIdAsc(1L)).thenReturn(List.of());

        assertThatThrownBy(() -> orderService.placeOrder(1L, new OrderDtos.PlaceOrderRequest(10L, null, "COD")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("empty");

        verify(orderRepository, never()).save(any());
        verify(cartItemRepository, never()).deleteByUserId(any());
    }

    @Test
    void placeOrder_addressOwnedByAnotherUser_throwsNotFound() {
        CartItem cartItem = CartItem.builder().id(1L).user(customer).medicine(otcMed).quantity(1).build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(cartItemRepository.findByUserIdOrderByIdAsc(1L)).thenReturn(List.of(cartItem));
        when(addressRepository.findByIdAndUserId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.placeOrder(1L, new OrderDtos.PlaceOrderRequest(99L, null, "COD")))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("address");

        verify(orderRepository, never()).save(any());
    }

    @Test
    void placeOrder_insufficientStock_throwsBadRequestWithoutSavingOrder() {
        CartItem cartItem = CartItem.builder().id(1L).user(customer).medicine(otcMed).quantity(25).build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(cartItemRepository.findByUserIdOrderByIdAsc(1L)).thenReturn(List.of(cartItem));
        when(addressRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(customerAddress));
        when(interactionCheckService.checkMedicinesAndActiveOrders(eq(1L), anyList())).thenReturn(noInteractionMatches());
        when(medicineRepository.deductStockAtomically(100L, 25)).thenReturn(0);

        assertThatThrownBy(() -> orderService.placeOrder(1L, new OrderDtos.PlaceOrderRequest(10L, null, "COD")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Insufficient stock");

        verify(orderRepository, never()).save(any());
    }

    @Test
    void placeOrder_inactiveMedicine_throwsBadRequest() {
        otcMed.setActive(false);
        CartItem cartItem = CartItem.builder().id(1L).user(customer).medicine(otcMed).quantity(1).build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(cartItemRepository.findByUserIdOrderByIdAsc(1L)).thenReturn(List.of(cartItem));
        when(addressRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(customerAddress));
        when(interactionCheckService.checkMedicinesAndActiveOrders(eq(1L), anyList())).thenReturn(noInteractionMatches());

        assertThatThrownBy(() -> orderService.placeOrder(1L, new OrderDtos.PlaceOrderRequest(10L, null, "COD")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("no longer available");

        verify(medicineRepository, never()).deductStockAtomically(any(), anyInt());
        verify(orderRepository, never()).save(any());
    }

    @Test
    void placeOrder_rxMedicineWithoutPrescription_throwsBadRequest() {
        CartItem cartItem = CartItem.builder().id(1L).user(customer).medicine(rxMed).quantity(1).build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(cartItemRepository.findByUserIdOrderByIdAsc(1L)).thenReturn(List.of(cartItem));
        when(addressRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(customerAddress));
        when(interactionCheckService.checkMedicinesAndActiveOrders(eq(1L), anyList())).thenReturn(noInteractionMatches());

        assertThatThrownBy(() -> orderService.placeOrder(1L, new OrderDtos.PlaceOrderRequest(10L, null, "COD")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("prescription");

        verify(orderRepository, never()).save(any());
    }

    @Test
    void placeOrder_prescriptionOwnedByAnotherUser_throwsNotFound() {
        CartItem cartItem = CartItem.builder().id(1L).user(customer).medicine(rxMed).quantity(1).build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(cartItemRepository.findByUserIdOrderByIdAsc(1L)).thenReturn(List.of(cartItem));
        when(addressRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(customerAddress));
        when(prescriptionRepository.findByIdAndUserId(77L, 1L)).thenReturn(Optional.empty());
        when(interactionCheckService.checkMedicinesAndActiveOrders(eq(1L), anyList())).thenReturn(noInteractionMatches());

        assertThatThrownBy(() -> orderService.placeOrder(1L, new OrderDtos.PlaceOrderRequest(10L, 77L, "COD")))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Prescription");
    }

    @Test
    void placeOrder_seriousInteractionMatch_setsPharmacistReviewFlagAndStaysPlaced() {
        CartItem cartItem = CartItem.builder().id(1L).user(customer).medicine(otcMed).quantity(1).build();
        var seriousMatch = new InteractionDtos.InteractionCheckResponse(
                true, true, 1,
                List.of(new InteractionDtos.InteractionMatch(
                        1L, "A", "B", InteractionSeverity.CRITICAL, true,
                        "Verified warning", "Official Source", List.of("Pacimol 650")
                )),
                "Serious interaction found"
        );

        when(userRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(cartItemRepository.findByUserIdOrderByIdAsc(1L)).thenReturn(List.of(cartItem));
        when(addressRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(customerAddress));
        when(interactionCheckService.checkMedicinesAndActiveOrders(eq(1L), anyList())).thenReturn(seriousMatch);
        when(medicineRepository.deductStockAtomically(100L, 1)).thenReturn(1);
        when(medicineRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(otcMed));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderDtos.OrderResponse res = orderService.placeOrder(1L, new OrderDtos.PlaceOrderRequest(10L, null, "COD"));

        assertThat(res.status()).isEqualTo(OrderStatus.PLACED);
        assertThat(res.requiresInteractionReview()).isTrue();
        assertThat(res.interactionApproved()).isFalse();
        assertThat(res.interactionSummary()).contains("CRITICAL").contains("Official Source");
    }

    // ---------- CONFIRMING / STATUS TRANSITION TESTS ----------

    @Test
    void updateStatus_plainOtcOrder_advancesToConfirmed() {
        Order order = Order.builder().id(30L).user(customer).address(customerAddress)
                .status(OrderStatus.PLACED).totalAmount(new BigDecimal("21.00"))
                .items(new ArrayList<>()).build();
        when(orderRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderDtos.OrderResponse res = orderService.updateStatus(30L, OrderStatus.CONFIRMED);

        assertThat(res.status()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void updateStatus_unreviewedRxOrder_blocksConfirmation() {
        Prescription rx = Prescription.builder().id(9L).user(customer).reviewed(false).approved(false).build();
        Order order = Order.builder().id(31L).user(customer).address(customerAddress).prescription(rx)
                .requiresRxApproval(true).status(OrderStatus.PLACED).totalAmount(new BigDecimal("96.00"))
                .items(new ArrayList<>()).build();
        when(orderRepository.findByIdForUpdate(31L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.updateStatus(31L, OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("pending");

        verify(orderRepository, never()).save(any());
    }

    @Test
    void updateStatus_unapprovedSubstitutionOrder_blocksConfirmation() {
        Order order = Order.builder().id(32L).user(customer).address(customerAddress)
                .requiresSubstitutionApproval(true).substitutionReviewed(false).substitutionApproved(false)
                .status(OrderStatus.PLACED).totalAmount(new BigDecimal("21.00"))
                .items(new ArrayList<>()).build();
        when(orderRepository.findByIdForUpdate(32L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.updateStatus(32L, OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("substitution");
    }

    @Test
    void updateStatus_cancelledOrDeliveredOrder_blocksModification() {
        Order cancelled = Order.builder().id(33L).user(customer).address(customerAddress)
                .status(OrderStatus.CANCELLED).totalAmount(BigDecimal.TEN).items(new ArrayList<>()).build();
        Order delivered = Order.builder().id(34L).user(customer).address(customerAddress)
                .status(OrderStatus.DELIVERED).totalAmount(BigDecimal.TEN).items(new ArrayList<>()).build();

        when(orderRepository.findByIdForUpdate(33L)).thenReturn(Optional.of(cancelled));
        when(orderRepository.findByIdForUpdate(34L)).thenReturn(Optional.of(delivered));

        assertThatThrownBy(() -> orderService.updateStatus(33L, OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cancelled");

        assertThatThrownBy(() -> orderService.updateStatus(34L, OrderStatus.CANCELLED))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("delivered");
    }

    @Test
    void updateStatus_adminSetsCancelled_restoresStockAtomically() {
        Order order = Order.builder().id(35L).user(customer).address(customerAddress)
                .status(OrderStatus.CONFIRMED).totalAmount(new BigDecimal("63.00"))
                .items(new ArrayList<>()).build();
        order.getItems().add(OrderItem.builder().id(1L).order(order).medicine(otcMed).quantity(3).unitPrice(otcMed.getPrice()).build());

        when(orderRepository.findByIdForUpdate(35L)).thenReturn(Optional.of(order));
        when(medicineRepository.addStockAtomically(100L, 3)).thenReturn(1);
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderDtos.OrderResponse res = orderService.updateStatus(35L, OrderStatus.CANCELLED);

        assertThat(res.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.isStockRestored()).isTrue();
        verify(medicineRepository).addStockAtomically(100L, 3);
    }

    // ---------- CANCELLING & OWNERSHIP TESTS ----------

    @Test
    void cancelOrder_ownerCancelsPlacedOrder_restoresStock() {
        Order order = Order.builder().id(40L).user(customer).address(customerAddress)
                .status(OrderStatus.PLACED).totalAmount(new BigDecimal("42.00"))
                .items(new ArrayList<>()).build();
        order.getItems().add(OrderItem.builder().id(1L).order(order).medicine(otcMed).quantity(2).unitPrice(otcMed.getPrice()).build());

        when(orderRepository.findByIdAndUserIdForUpdate(40L, 1L)).thenReturn(Optional.of(order));
        when(medicineRepository.addStockAtomically(100L, 2)).thenReturn(1);
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderDtos.OrderResponse res = orderService.cancelOrder(1L, 40L, false);

        assertThat(res.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.isStockRestored()).isTrue();
        verify(medicineRepository).addStockAtomically(100L, 2);
    }

    @Test
    void cancelOrder_alreadyCancelled_throwsBadRequestWithoutDoubleRestoringStock() {
        Order order = Order.builder().id(41L).user(customer).address(customerAddress)
                .status(OrderStatus.CANCELLED).stockRestored(true).totalAmount(new BigDecimal("21.00"))
                .items(new ArrayList<>()).build();
        order.getItems().add(OrderItem.builder().id(1L).order(order).medicine(otcMed).quantity(2).unitPrice(otcMed.getPrice()).build());

        when(orderRepository.findByIdAndUserIdForUpdate(41L, 1L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.cancelOrder(1L, 41L, false))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already cancelled");

        verify(medicineRepository, never()).addStockAtomically(any(), anyInt());
    }

    @Test
    void cancelOrder_shippedOrDelivered_throwsBadRequestWithoutRestoringStock() {
        Order shipped = Order.builder().id(42L).user(customer).address(customerAddress)
                .status(OrderStatus.SHIPPED).totalAmount(BigDecimal.TEN).items(new ArrayList<>()).build();
        when(orderRepository.findByIdAndUserIdForUpdate(42L, 1L)).thenReturn(Optional.of(shipped));

        assertThatThrownBy(() -> orderService.cancelOrder(1L, 42L, false))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cannot be cancelled");

        verify(medicineRepository, never()).addStockAtomically(any(), anyInt());
    }

    @Test
    void ownership_customerCannotViewOrCancelAnotherUsersOrder() {
        when(orderRepository.findByIdAndUserId(99L, 1L)).thenReturn(Optional.empty());
        when(orderRepository.findByIdAndUserIdForUpdate(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.getOrderForUser(1L, 99L, false))
                .isInstanceOf(ResourceNotFoundException.class);

        assertThatThrownBy(() -> orderService.cancelOrder(1L, 99L, false))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(medicineRepository, never()).addStockAtomically(any(), anyInt());
    }

    @Test
    void ownership_adminCanViewAnotherUsersOrder() {
        User other = User.builder().id(2L).name("Bob").email("bob@test.local").role(Role.ROLE_USER).build();
        Order order = Order.builder().id(99L).user(other).address(customerAddress)
                .status(OrderStatus.PLACED).totalAmount(BigDecimal.TEN).items(new ArrayList<>()).build();
        when(orderRepository.findById(99L)).thenReturn(Optional.of(order));

        OrderDtos.OrderResponse res = orderService.getOrderForUser(999L, 99L, true);

        assertThat(res.id()).isEqualTo(99L);
        assertThat(res.userId()).isEqualTo(2L);
    }

    @Test
    void ownership_addressAndPrescriptionChecksEnforced() {
        AddressDtos.AddressRequest req = new AddressDtos.AddressRequest(
                "Alice", "9876543210", "1 Main St", "City", "State", "560001");
        when(addressRepository.findByIdAndUserId(55L, 1L)).thenReturn(Optional.empty());
        when(prescriptionRepository.findByIdAndUserId(66L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> addressService.update(1L, 55L, req))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> addressService.delete(1L, 55L))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> prescriptionService.getAccessiblePrescriptionEntity(1L, false, 66L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
