package com.example.medcare;

import com.example.medcare.dto.CartDtos;
import com.example.medcare.dto.MedicineDtos;
import com.example.medcare.dto.OrderDtos;
import com.example.medcare.dto.PharmacyDtos;
import com.example.medcare.entity.*;
import com.example.medcare.repository.AddressRepository;
import com.example.medcare.repository.AuditLogRepository;
import com.example.medcare.repository.UserRepository;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.security.JwtService;
import com.example.medcare.service.CartService;
import com.example.medcare.service.OrderService;
import com.example.medcare.service.PharmacyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MultiPharmacyRoleTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private AddressRepository addressRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private PharmacyService pharmacyService;
    @Autowired private CartService cartService;
    @Autowired private OrderService orderService;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private User admin;
    private User customer;
    private String adminToken;
    private String customerToken;
    private String pharmaAToken;
    private String pharmaBToken;
    private PharmacyDtos.PharmacyResponse pharmacyA;
    private PharmacyDtos.PharmacyResponse pharmacyB;
    private Address customerAddr;

    @BeforeEach
    void setUp() {
        admin = userRepository.save(User.builder()
                .name("Platform Admin").email("admin.mp@test.local").password("hashed").role(Role.ROLE_ADMIN).build());
        customer = userRepository.save(User.builder()
                .name("Customer MP").email("cust.mp@test.local").password("hashed").role(Role.ROLE_USER).build());
        adminToken = jwtService.generateToken(new CustomUserDetails(admin));
        customerToken = jwtService.generateToken(new CustomUserDetails(customer));
        customerAddr = addressRepository.save(Address.builder()
                .user(customer).fullName("Customer MP").phone("9876543210").street("10 MP Rd")
                .city("Bengaluru").state("Karnataka").pincode("560001").build());

        pharmacyA = pharmacyService.createPharmacyWithPharmacist(new PharmacyDtos.CreatePharmacyRequest(
                "Alpha Pharmacy", "LIC-ALPHA-01", "9800000001", "1 Alpha St", "Bengaluru", "Karnataka", "560001",
                true, "Dr. Alpha", "alpha@test.local", "Pharma@123"
        ));
        pharmacyB = pharmacyService.createPharmacyWithPharmacist(new PharmacyDtos.CreatePharmacyRequest(
                "Beta Pharmacy", "LIC-BETA-02", "9800000002", "2 Beta St", "Mysuru", "Karnataka", "570001",
                true, "Dr. Beta", "beta@test.local", "Pharma@123"
        ));

        User pharmaA = userRepository.findByEmailIgnoreCase("alpha@test.local").orElseThrow();
        User pharmaB = userRepository.findByEmailIgnoreCase("beta@test.local").orElseThrow();
        pharmaAToken = jwtService.generateToken(new CustomUserDetails(pharmaA));
        pharmaBToken = jwtService.generateToken(new CustomUserDetails(pharmaB));
    }

    @Test
    void rbac_isolatesAdminPharmacyAndCustomerEndpoints() throws Exception {
        // Public list exposes approved active pharmacies
        mockMvc.perform(get("/api/pharmacies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Customer cannot access /api/pharmacy/** or /api/admin/**
        mockMvc.perform(get("/api/pharmacy/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/pharmacies").header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // Pharmacist can access own /api/pharmacy/** but CANNOT access /api/admin/**
        mockMvc.perform(get("/api/pharmacy/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pharmacy.name").value("Alpha Pharmacy"));
        mockMvc.perform(get("/api/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/audit-logs").header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/interactions").header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/pharmacies").header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken))
                .andExpect(status().isForbidden());

        // Admin can manage pharmacies
        mockMvc.perform(get("/api/admin/pharmacies").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void crossPharmacyIsolation_blocksEditingOtherPharmacyMedicineAndOrders() throws Exception {
        MedicineDtos.MedicineRequest medBReq = new MedicineDtos.MedicineRequest(
                "BetaTab", "Paracetamol 500mg", "Paracetamol", "500mg", "BetaLab",
                "Pain & Fever", "Tablet", "Owned by Beta", new BigDecimal("25.00"), 12,
                false, false, "BETA-1", LocalDate.now().plusMonths(12), null, true
        );
        MedicineDtos.MedicineResponse medB = pharmacyService.createMedicine(pharmacyB.id(), medBReq);

        // Pharmacist A CANNOT update or delete Beta's medicine
        mockMvc.perform(put("/api/pharmacy/medicines/" + medB.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(medBReq)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/pharmacy/medicines/" + medB.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken))
                .andExpect(status().isForbidden());

        // Customer places an order for Beta's medicine
        cartService.addItem(customer.getId(), new CartDtos.AddToCartRequest(medB.id(), 2));
        OrderDtos.OrderResponse orderB = orderService.placeOrder(
                customer.getId(), new OrderDtos.PlaceOrderRequest(customerAddr.getId(), null, "COD"));

        // Beta sees the order; Alpha sees ZERO orders and gets 403 trying to update Beta's order
        mockMvc.perform(get("/api/pharmacy/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/pharmacy/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(put("/api/pharmacy/orders/" + orderB.id() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isForbidden());

        // Beta CAN confirm its own order
        mockMvc.perform(put("/api/pharmacy/orders/" + orderB.id() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void suspendedPharmacy_blocksMutationsAndAuditLogsPharmacistRole() throws Exception {
        MedicineDtos.MedicineRequest medAReq = new MedicineDtos.MedicineRequest(
                "AlphaTab", "Cetirizine 10mg", "Cetirizine", "10mg", "AlphaLab",
                "Allergy & Cold", "Tablet", "Owned by Alpha", new BigDecimal("18.00"), 10,
                false, false, "ALPHA-1", LocalDate.now().plusMonths(12), null, true
        );
        // Pharmacist A creates medicine -> audited with ROLE_PHARMACIST
        mockMvc.perform(post("/api/pharmacy/medicines")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(medAReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pharmacyName").value("Alpha Pharmacy"));

        assertThat(auditLogRepository.findAll())
                .anyMatch(l -> l.getAction() == AuditAction.STOCK_INITIALIZED
                        && "alpha@test.local".equals(l.getActorEmail())
                        && "ROLE_PHARMACIST".equals(l.getActorRole()));

        // Admin suspends Alpha Pharmacy
        mockMvc.perform(put("/api/admin/pharmacies/" + pharmacyA.id() + "/approval")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":false,\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approved").value(false));

        // Suspended Alpha pharmacist is blocked from adding new medicines
        mockMvc.perform(post("/api/pharmacy/medicines")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(medAReq)))
                .andExpect(status().isForbidden());
    }

    @Test
    void pharmacistIsSoleControllerOverMedicinesStockOrdersAndPrescriptions() throws Exception {
        MedicineDtos.MedicineRequest medReq = new MedicineDtos.MedicineRequest(
                "SoleCtrlTab", "Paracetamol 650mg", "Paracetamol", "650mg", "CtrlLab",
                "Pain & Fever", "Tablet", "Pharmacist controlled", new BigDecimal("22.00"), 10,
                false, false, "CTRL-1", LocalDate.now().plusMonths(12), null, true
        );

        // Admin is BLOCKED (403) from creating medicines directly via /api/medicines
        mockMvc.perform(post("/api/medicines")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(medReq)))
                .andExpect(status().isForbidden());

        // Admin mutation endpoints under /api/admin/{medicines,orders,prescriptions} no longer exist (405 / 404)
        mockMvc.perform(post("/api/admin/medicines")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(medReq)))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(put("/api/admin/orders/1/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/admin/prescriptions/1/review")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true,\"pharmacistNotes\":\"Attempt by admin\"}"))
                .andExpect(status().isNotFound());

        // Pharmacist creates medicine and alters stock using PATCH delta + exact value
        MedicineDtos.MedicineResponse created = pharmacyService.createMedicine(pharmacyA.id(), medReq);
        mockMvc.perform(patch("/api/pharmacy/medicines/" + created.id() + "/stock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"delta\":5,\"reason\":\"Restock delivery\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(15));

        mockMvc.perform(patch("/api/pharmacy/medicines/" + created.id() + "/stock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"delta\":-20,\"reason\":\"Too much reduction\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/pharmacy/medicines/" + created.id() + "/stock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pharmaAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stockQuantity\":8,\"reason\":\"Cycle count\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(8));

        assertThat(auditLogRepository.findAll())
                .anyMatch(l -> l.getAction() == AuditAction.STOCK_UPDATED
                        && "alpha@test.local".equals(l.getActorEmail())
                        && "ROLE_PHARMACIST".equals(l.getActorRole())
                        && "15".equals(l.getNewValue()));
    }
}
