package com.example.medcare;

import com.example.medcare.dto.CartDtos;
import com.example.medcare.dto.MedicineDtos;
import com.example.medcare.dto.OrderDtos;
import com.example.medcare.dto.PrescriptionDtos;
import com.example.medcare.entity.*;
import com.example.medcare.repository.AddressRepository;
import com.example.medcare.repository.AuditLogRepository;
import com.example.medcare.repository.UserRepository;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.security.JwtService;
import com.example.medcare.service.CartService;
import com.example.medcare.service.MedicineService;
import com.example.medcare.service.OrderService;
import com.example.medcare.service.PrescriptionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuditLogFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private AddressRepository addressRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private MedicineService medicineService;
    @Autowired private CartService cartService;
    @Autowired private OrderService orderService;
    @Autowired private PrescriptionService prescriptionService;

    private User admin;
    private User customer;
    private String adminToken;
    private String customerToken;
    private Address customerAddr;

    @BeforeEach
    void setUp() {
        admin = userRepository.save(User.builder()
                .name("Chief Pharmacist").email("pharma.audit@test.local").password("hashed").role(Role.ROLE_ADMIN).build());
        customer = userRepository.save(User.builder()
                .name("Alice Audit").email("alice.audit@test.local").password("hashed").role(Role.ROLE_USER).build());
        adminToken = jwtService.generateToken(new CustomUserDetails(admin));
        customerToken = jwtService.generateToken(new CustomUserDetails(customer));
        customerAddr = addressRepository.save(Address.builder()
                .user(customer).fullName("Alice Audit").phone("9876543210").street("10 Audit Ln")
                .city("Bengaluru").state("Karnataka").pincode("560001").build());
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(User user) {
        CustomUserDetails details = new CustomUserDetails(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );
    }

    @Test
    void recordsStockChangesAndOrderDeductionAndRestorationWithActor() {
        authenticateAs(admin);
        MedicineDtos.MedicineResponse created = medicineService.create(new MedicineDtos.MedicineRequest(
                "AuditMed", "Paracetamol 500mg", "Paracetamol", "500mg", "AuditLab",
                "Pain & Fever", "Tablet", "Audit test med", new BigDecimal("15.00"), 10,
                false, false, "AUD-1", LocalDate.now().plusMonths(12), null, true
        ));

        // Admin updates stock 10 -> 25
        medicineService.update(created.id(), new MedicineDtos.MedicineRequest(
                "AuditMed", "Paracetamol 500mg", "Paracetamol", "500mg", "AuditLab",
                "Pain & Fever", "Tablet", "Audit test med", new BigDecimal("15.00"), 25,
                false, false, "AUD-1", LocalDate.now().plusMonths(12), null, true
        ));

        // Customer places order for 3 -> stock 25 -> 22
        authenticateAs(customer);
        cartService.addItem(customer.getId(), new CartDtos.AddToCartRequest(created.id(), 3));
        OrderDtos.OrderResponse order = orderService.placeOrder(
                customer.getId(), new OrderDtos.PlaceOrderRequest(customerAddr.getId(), null, "COD"));

        // Customer cancels order -> stock 22 -> 25
        orderService.cancelOrder(customer.getId(), order.id(), false);

        List<AuditLog> logs = auditLogRepository.findAll();
        assertThat(logs).extracting(AuditLog::getAction).containsExactlyInAnyOrder(
                AuditAction.STOCK_INITIALIZED,
                AuditAction.STOCK_UPDATED,
                AuditAction.STOCK_DEDUCTED_ORDER,
                AuditAction.STOCK_RESTORED_CANCEL
        );

        AuditLog stockUpdate = logs.stream()
                .filter(l -> l.getAction() == AuditAction.STOCK_UPDATED)
                .findFirst().orElseThrow();
        assertThat(stockUpdate.getActorEmail()).isEqualTo("pharma.audit@test.local");
        assertThat(stockUpdate.getActorRole()).isEqualTo("ROLE_ADMIN");
        assertThat(stockUpdate.getPreviousValue()).isEqualTo("10");
        assertThat(stockUpdate.getNewValue()).isEqualTo("25");
        assertThat(stockUpdate.getDelta()).isEqualTo(15);

        AuditLog deduction = logs.stream()
                .filter(l -> l.getAction() == AuditAction.STOCK_DEDUCTED_ORDER)
                .findFirst().orElseThrow();
        assertThat(deduction.getActorEmail()).isEqualTo("alice.audit@test.local");
        assertThat(deduction.getPreviousValue()).isEqualTo("25");
        assertThat(deduction.getNewValue()).isEqualTo("22");
        assertThat(deduction.getDelta()).isEqualTo(-3);

        AuditLog restoration = logs.stream()
                .filter(l -> l.getAction() == AuditAction.STOCK_RESTORED_CANCEL)
                .findFirst().orElseThrow();
        assertThat(restoration.getActorEmail()).isEqualTo("alice.audit@test.local");
        assertThat(restoration.getPreviousValue()).isEqualTo("22");
        assertThat(restoration.getNewValue()).isEqualTo("25");
        assertThat(restoration.getDelta()).isEqualTo(3);
    }

    @Test
    void recordsPrescriptionReviewAndRedactsSecrets() {
        byte[] validPng = new byte[] {
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        authenticateAs(customer);
        PrescriptionDtos.PrescriptionResponse rx = prescriptionService.upload(
                customer.getId(),
                new MockMultipartFile("file", "rx_audit.png", "image/png", validPng),
                "Rx summary"
        );

        authenticateAs(admin);
        prescriptionService.review(rx.id(), new PrescriptionDtos.ReviewPrescriptionRequest(
                true, "Valid Rx. password=SuperSecretValue token=abc123xyz"
        ));

        AuditLog log = auditLogRepository.findAll().stream()
                .filter(l -> l.getAction() == AuditAction.PRESCRIPTION_APPROVED)
                .findFirst().orElseThrow();

        assertThat(log.getActorEmail()).isEqualTo("pharma.audit@test.local");
        assertThat(log.getPreviousValue()).isEqualTo("PENDING");
        assertThat(log.getNewValue()).isEqualTo("APPROVED");
        assertThat(log.getDetails()).contains("[REDACTED]");
        assertThat(log.getDetails()).doesNotContain("SuperSecretValue");
        assertThat(log.getDetails()).doesNotContain("abc123xyz");
    }

    @Test
    void auditLogEndpoint_isReadOnlyAndAdminOnly() throws Exception {
        // Unauthenticated -> 401
        mockMvc.perform(get("/api/admin/audit-logs"))
                .andExpect(status().isUnauthorized());

        // Customer -> 403
        mockMvc.perform(get("/api/admin/audit-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // Admin GET -> 200
        mockMvc.perform(get("/api/admin/audit-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        // Read-only enforcement: POST rejected with 405, DELETE on unknown sub-resource returns 404
        mockMvc.perform(post("/api/admin/audit-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/admin/audit-logs/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }
}
