package com.example.medcare;

import com.example.medcare.dto.CartDtos;
import com.example.medcare.dto.OrderDtos;
import com.example.medcare.entity.Address;
import com.example.medcare.entity.Medicine;
import com.example.medcare.entity.Role;
import com.example.medcare.entity.User;
import com.example.medcare.repository.AddressRepository;
import com.example.medcare.repository.MedicineRepository;
import com.example.medcare.repository.UserRepository;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.security.JwtService;
import com.example.medcare.service.CartService;
import com.example.medcare.service.OrderService;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OrderBillPdfAndSnapshotTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private AddressRepository addressRepository;
    @Autowired private MedicineRepository medicineRepository;
    @Autowired private CartService cartService;
    @Autowired private OrderService orderService;

    private User owner;
    private User otherUser;
    private User admin;
    private String ownerToken;
    private String otherToken;
    private String adminToken;
    private Address ownerAddr;
    private Medicine med;

    @BeforeEach
    void setUp() {
        owner = userRepository.save(User.builder()
                .name("Alice Bill").email("alice.bill@test.local").password("hashed").role(Role.ROLE_USER).build());
        otherUser = userRepository.save(User.builder()
                .name("Eve Other").email("eve.bill@test.local").password("hashed").role(Role.ROLE_USER).build());
        admin = userRepository.save(User.builder()
                .name("Admin Bill").email("admin.bill@test.local").password("hashed").role(Role.ROLE_ADMIN).build());

        ownerToken = jwtService.generateToken(new CustomUserDetails(owner));
        otherToken = jwtService.generateToken(new CustomUserDetails(otherUser));
        adminToken = jwtService.generateToken(new CustomUserDetails(admin));

        ownerAddr = addressRepository.save(Address.builder()
                .user(owner).fullName("Alice Bill").phone("9876543210").street("42 MG Road")
                .city("Bengaluru").state("Karnataka").pincode("560001").build());

        med = medicineRepository.save(Medicine.builder()
                .name("PriceSnapTab").activeSalt("Paracetamol 500mg").ingredient("Paracetamol").strength("500mg")
                .dosageForm("Tablet").manufacturer("SnapLab").category("Pain & Fever")
                .price(new BigDecimal("25.00")).stockQuantity(20).rxRequired(false)
                .batchNumber("SNAP-1").expiryDate(LocalDate.now().plusMonths(12)).active(true).build());
    }

    @Test
    void unitPriceIsLockedAtOrderPlacement_andPdfBillReflectsSavedPriceAsUnpaid() throws Exception {
        // Place old order at Rs. 25.00 x 2 = Rs. 50.00
        cartService.addItem(owner.getId(), new CartDtos.AddToCartRequest(med.getId(), 2));
        OrderDtos.OrderResponse oldOrder = orderService.placeOrder(
                owner.getId(), new OrderDtos.PlaceOrderRequest(ownerAddr.getId(), null, "COD"));

        assertThat(oldOrder.paymentStatus()).isEqualTo("UNPAID");
        assertThat(oldOrder.totalAmount()).isEqualByComparingTo("50.00");
        assertThat(oldOrder.items().getFirst().unitPrice()).isEqualByComparingTo("25.00");

        // Later catalog price change: Rs. 25.00 -> Rs. 99.00
        Medicine updated = medicineRepository.findById(med.getId()).orElseThrow();
        updated.setPrice(new BigDecimal("99.00"));
        medicineRepository.saveAndFlush(updated);

        // Old order MUST retain its locked snapshot price (25.00 / 50.00)
        OrderDtos.OrderResponse fetchedOld = orderService.getOrderForUser(owner.getId(), oldOrder.id(), false);
        assertThat(fetchedOld.items().getFirst().unitPrice()).isEqualByComparingTo("25.00");
        assertThat(fetchedOld.items().getFirst().lineTotal()).isEqualByComparingTo("50.00");
        assertThat(fetchedOld.totalAmount()).isEqualByComparingTo("50.00");
        assertThat(fetchedOld.paymentStatus()).isEqualTo("UNPAID");

        // New order placed AFTER price change uses Rs. 99.00
        cartService.addItem(owner.getId(), new CartDtos.AddToCartRequest(med.getId(), 1));
        OrderDtos.OrderResponse newOrder = orderService.placeOrder(
                owner.getId(), new OrderDtos.PlaceOrderRequest(ownerAddr.getId(), null, "COD"));
        assertThat(newOrder.items().getFirst().unitPrice()).isEqualByComparingTo("99.00");
        assertThat(newOrder.totalAmount()).isEqualByComparingTo("99.00");

        // Owner downloads PDF bill for OLD order
        MvcResult ownerResult = mockMvc.perform(get("/api/orders/" + oldOrder.id() + "/bill")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"medcare-bill-order-" + oldOrder.id() + ".pdf\""))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store, max-age=0"))
                .andReturn();

        byte[] pdfBytes = ownerResult.getResponse().getContentAsByteArray();
        assertThat(new String(pdfBytes, 0, Math.min(5, pdfBytes.length), StandardCharsets.US_ASCII))
                .isEqualTo("%PDF-");

        try (PdfReader reader = new PdfReader(pdfBytes)) {
            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(text).contains("PriceSnapTab");
            assertThat(text).contains("Rs. 25.00");
            assertThat(text).contains("Rs. 50.00");
            assertThat(text).doesNotContain("99.00");
            assertThat(text).contains("UNPAID");
            assertThat(text).contains("NOT PAID");
        }
    }

    @Test
    void pdfBillEndpoint_onlyOwnerOrAdminCanAccess() throws Exception {
        cartService.addItem(owner.getId(), new CartDtos.AddToCartRequest(med.getId(), 1));
        OrderDtos.OrderResponse order = orderService.placeOrder(
                owner.getId(), new OrderDtos.PlaceOrderRequest(ownerAddr.getId(), null, "COD"));

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/orders/" + order.id() + "/bill"))
                .andExpect(status().isUnauthorized());

        // Another customer -> 404 (cannot access or enumerate)
        mockMvc.perform(get("/api/orders/" + order.id() + "/bill")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isNotFound());

        // Owner -> 200 PDF
        mockMvc.perform(get("/api/orders/" + order.id() + "/bill")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE));

        // Admin -> 200 PDF
        mockMvc.perform(get("/api/orders/" + order.id() + "/bill")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE));
    }
}
