package com.example.medcare;

import com.example.medcare.dto.CartDtos;
import com.example.medcare.dto.OrderDtos;
import com.example.medcare.dto.PrescriptionDtos;
import com.example.medcare.entity.*;
import com.example.medcare.exception.BadRequestException;
import com.example.medcare.repository.*;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.security.JwtService;
import com.example.medcare.service.CartService;
import com.example.medcare.service.OrderService;
import com.example.medcare.service.PrescriptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration tests running against the isolated H2 `medcare_test_db` database
 * (medcare.seed.enabled=false) with transactional rollback per test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OrderFlowIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private AddressRepository addressRepository;
    @Autowired private MedicineRepository medicineRepository;
    @Autowired private CartService cartService;
    @Autowired private OrderService orderService;
    @Autowired private PrescriptionService prescriptionService;

    private User alice;
    private User bob;
    private User admin;
    private String aliceToken;
    private String bobToken;
    private String adminToken;
    private Address aliceAddr;
    private Medicine otcMed;
    private Medicine rxMed;

    @BeforeEach
    void setUp() {
        alice = userRepository.save(User.builder()
                .name("Alice").email("alice.int@test.local").password("hashed").role(Role.ROLE_USER).build());
        bob = userRepository.save(User.builder()
                .name("Bob").email("bob.int@test.local").password("hashed").role(Role.ROLE_USER).build());
        admin = userRepository.save(User.builder()
                .name("Admin").email("admin.int@test.local").password("hashed").role(Role.ROLE_ADMIN).build());

        aliceToken = jwtService.generateToken(new CustomUserDetails(alice));
        bobToken = jwtService.generateToken(new CustomUserDetails(bob));
        adminToken = jwtService.generateToken(new CustomUserDetails(admin));

        aliceAddr = addressRepository.save(Address.builder()
                .user(alice).fullName("Alice").phone("9876543210").street("10 Oak Rd")
                .city("Bengaluru").state("Karnataka").pincode("560001").build());

        otcMed = medicineRepository.save(Medicine.builder()
                .name("IntOtcMed").activeSalt("Paracetamol 500mg").ingredient("Paracetamol").strength("500mg")
                .dosageForm("Tablet").manufacturer("TestLab").category("Pain & Fever")
                .price(new BigDecimal("20.00")).stockQuantity(10).rxRequired(false)
                .batchNumber("INT-1").expiryDate(LocalDate.now().plusMonths(12)).active(true).build());

        rxMed = medicineRepository.save(Medicine.builder()
                .name("IntRxMed").activeSalt("Azithromycin 500mg").ingredient("Azithromycin").strength("500mg")
                .dosageForm("Tablet").manufacturer("TestLab").category("Antibiotics")
                .price(new BigDecimal("100.00")).stockQuantity(6).rxRequired(true)
                .batchNumber("INT-2").expiryDate(LocalDate.now().plusMonths(12)).active(true).build());
    }

    @Test
    void fullOrderLifecycle_confirmCancelAndStockConsistency_inSeparateTestDb() {
        // Place order for 4 units -> stock drops 10 -> 6
        cartService.addItem(alice.getId(), new CartDtos.AddToCartRequest(otcMed.getId(), 4));
        OrderDtos.OrderResponse placed = orderService.placeOrder(
                alice.getId(), new OrderDtos.PlaceOrderRequest(aliceAddr.getId(), null, "COD"));

        assertThat(placed.status()).isEqualTo(OrderStatus.PLACED);
        assertThat(medicineRepository.findById(otcMed.getId()).orElseThrow().getStockQuantity()).isEqualTo(6);
        assertThat(cartService.getCart(alice.getId()).items()).isEmpty();

        // Admin confirms order
        OrderDtos.OrderResponse confirmed = orderService.updateStatus(placed.id(), OrderStatus.CONFIRMED);
        assertThat(confirmed.status()).isEqualTo(OrderStatus.CONFIRMED);

        // Cancel restores stock back to 10
        OrderDtos.OrderResponse cancelled = orderService.cancelOrder(alice.getId(), placed.id(), false);
        assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(medicineRepository.findById(otcMed.getId()).orElseThrow().getStockQuantity()).isEqualTo(10);

        // Cannot re-confirm a cancelled order
        assertThatThrownBy(() -> orderService.updateStatus(placed.id(), OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void httpOwnershipAndRbacChecks_blockCrossUserAndNonAdminAccess() throws Exception {
        // Alice places an OTC order and uploads a private prescription
        cartService.addItem(alice.getId(), new CartDtos.AddToCartRequest(otcMed.getId(), 1));
        OrderDtos.OrderResponse aliceOrder = orderService.placeOrder(
                alice.getId(), new OrderDtos.PlaceOrderRequest(aliceAddr.getId(), null, "COD"));

        byte[] validPng = new byte[] {
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        PrescriptionDtos.PrescriptionResponse aliceRx = prescriptionService.upload(
                alice.getId(),
                new MockMultipartFile("file", "alice_rx.png", "image/png", validPng),
                "Alice RX"
        );

        // Owner can view her own order & prescription file
        mockMvc.perform(get("/api/orders/" + aliceOrder.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/prescriptions/" + aliceRx.id() + "/file")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk());

        // Bob CANNOT view/cancel Alice's order, view her prescription, or read her dashboard
        mockMvc.perform(get("/api/orders/" + aliceOrder.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/orders/" + aliceOrder.id() + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/prescriptions/" + aliceRx.id() + "/file")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/user/dashboard/" + alice.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        // Customer CANNOT access admin endpoints; Admin CAN
        mockMvc.perform(get("/api/admin/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/prescriptions/" + aliceRx.id() + "/file")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Verify stock was NOT restored by Bob's failed cancel attempt
        assertThat(medicineRepository.findById(otcMed.getId()).orElseThrow().getStockQuantity()).isEqualTo(9);
    }

    @Test
    void rxOrder_requiresPharmacistApprovalBeforeAdvancing() {
        byte[] validPng = new byte[] {
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        PrescriptionDtos.PrescriptionResponse rx = prescriptionService.upload(
                alice.getId(),
                new MockMultipartFile("file", "rx_int.png", "image/png", validPng),
                "Rx upload"
        );

        cartService.addItem(alice.getId(), new CartDtos.AddToCartRequest(rxMed.getId(), 2));
        OrderDtos.OrderResponse rxOrder = orderService.placeOrder(
                alice.getId(), new OrderDtos.PlaceOrderRequest(aliceAddr.getId(), rx.id(), "COD"));

        assertThat(rxOrder.status()).isEqualTo(OrderStatus.PLACED);
        assertThat(medicineRepository.findById(rxMed.getId()).orElseThrow().getStockQuantity()).isEqualTo(4);

        // Blocked until pharmacist reviews
        assertThatThrownBy(() -> orderService.updateStatus(rxOrder.id(), OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class);

        // Rejecting cancels order and restores stock back to 6
        prescriptionService.review(rx.id(), new PrescriptionDtos.ReviewPrescriptionRequest(false, "Illegible strength"));
        assertThat(orderService.getOrderForUser(alice.getId(), rxOrder.id(), false).status())
                .isEqualTo(OrderStatus.CANCELLED);
        assertThat(medicineRepository.findById(rxMed.getId()).orElseThrow().getStockQuantity()).isEqualTo(6);
    }
}
