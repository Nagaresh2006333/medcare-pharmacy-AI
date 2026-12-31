package com.example.medcare;

import com.example.medcare.ai.CartSafetyService;
import com.example.medcare.ai.GeminiClientFactory;
import com.example.medcare.ai.PrescriptionScannerService;
import com.example.medcare.dto.CartDtos;
import com.example.medcare.dto.InteractionDtos;
import com.example.medcare.dto.MedicineDtos;
import com.example.medcare.dto.OrderDtos;
import com.example.medcare.dto.PrescriptionDtos;
import com.example.medcare.entity.InteractionSeverity;
import com.example.medcare.entity.Medicine;
import com.example.medcare.entity.OrderStatus;
import com.example.medcare.exception.BadRequestException;
import com.example.medcare.repository.AddressRepository;
import com.example.medcare.repository.IngredientInteractionRepository;
import com.example.medcare.repository.MedicineRepository;
import com.example.medcare.repository.UserRepository;
import com.example.medcare.service.CartService;
import com.example.medcare.service.FileStorageService;
import com.example.medcare.service.IngredientOverlapService;
import com.example.medcare.service.InteractionCheckService;
import com.example.medcare.service.InventoryAlertService;
import com.example.medcare.service.MedicineService;
import com.example.medcare.service.OrderService;
import com.example.medcare.service.PrescriptionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class MedCareApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MedicineRepository medicineRepository;

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private CartService cartService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private CartSafetyService cartSafetyService;

    @Autowired
    private GeminiClientFactory geminiClientFactory;

    @Autowired
    private MedicineService medicineService;

    @Autowired
    private IngredientOverlapService ingredientOverlapService;

    @Autowired
    private PrescriptionService prescriptionService;

    @Autowired
    private PrescriptionScannerService prescriptionScannerService;

    @Autowired
    private FileStorageService fileStorageService;

    @Autowired
    private InteractionCheckService interactionCheckService;

    @Autowired
    private IngredientInteractionRepository interactionRepository;

    @Autowired
    private InventoryAlertService inventoryAlertService;

    @Test
    void contextLoadsAndSeedsDemoData() {
        assertThat(userRepository.existsByEmailIgnoreCase("admin@medcare.local")).isTrue();
        assertThat(userRepository.existsByEmailIgnoreCase("user@medcare.local")).isTrue();
        assertThat(medicineRepository.count()).isGreaterThanOrEqualTo(20);
    }

    @Test
    void publicEndpointsRespondAndProtectedEndpointsRequireAuth() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/ai/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value(geminiClientFactory.getMode()));

        mockMvc.perform(get("/api/medicines"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/cart"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void orderPlacementDeductsStockAndCancellationRestoresIt() {
        var user = userRepository.findByEmailIgnoreCase("user@medcare.local").orElseThrow();
        var address = addressRepository.findByUserIdOrderByIdDesc(user.getId()).getFirst();
        Medicine med = medicineRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(m -> !m.isRxRequired() && m.getStockQuantity() >= 5)
                .findFirst()
                .orElseThrow();

        int initialStock = med.getStockQuantity();

        cartService.clearCart(user.getId());
        cartService.addItem(user.getId(), new CartDtos.AddToCartRequest(med.getId(), 2));

        OrderDtos.OrderResponse placed = orderService.placeOrder(
                user.getId(),
                new OrderDtos.PlaceOrderRequest(address.getId(), null, "COD")
        );

        assertThat(placed.status()).isEqualTo(OrderStatus.PLACED);
        assertThat(medicineRepository.findById(med.getId()).orElseThrow().getStockQuantity())
                .isEqualTo(initialStock - 2);

        OrderDtos.OrderResponse cancelled = orderService.cancelOrder(user.getId(), placed.id(), false);
        assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(medicineRepository.findById(med.getId()).orElseThrow().getStockQuantity())
                .isEqualTo(initialStock);
    }

    @Test
    void duplicateSaltSafetyCheckDetectsOverlap() {
        List<Medicine> paracetamolMeds = medicineRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(m -> m.getActiveSalt().toLowerCase().contains("paracetamol"))
                .limit(2)
                .toList();

        assertThat(paracetamolMeds).hasSize(2);

        var user = userRepository.findByEmailIgnoreCase("user@medcare.local").orElseThrow();
        var result = cartSafetyService.checkSafety(
                user.getId(),
                paracetamolMeds.stream().map(Medicine::getId).toList()
        );

        assertThat(result.hasWarnings()).isTrue();
        assertThat(result.alerts())
                .anyMatch(a -> "DUPLICATE_SALT".equals(a.type()) && "HIGH".equals(a.severity()));
    }

    @Test
    void medicineFieldsCanBeUpdatedAndCrossOrderMultiIngredientOverlapIsDetected() {
        var user = userRepository.findByEmailIgnoreCase("user@medcare.local").orElseThrow();
        var address = addressRepository.findByUserIdOrderByIdDesc(user.getId()).getFirst();

        // 1. Multi-ingredient parsing check (pure Java rule)
        assertThat(ingredientOverlapService.parseIngredientsFromText("Amoxicillin 500mg + Clavulanic Acid 125mg"))
                .containsExactly("Amoxicillin", "Clavulanic Acid");
        assertThat(ingredientOverlapService.parseIngredientsFromText("Paracetamol 500mg, Caffeine 65mg"))
                .containsExactly("Paracetamol", "Caffeine");

        // 2. Admin edits ingredient, strength, dosageForm, prescriptionRequired, and expiryDate
        LocalDate newExpiry = LocalDate.now().plusMonths(20);
        MedicineDtos.MedicineResponse multiMed = medicineService.create(new MedicineDtos.MedicineRequest(
                "ColdRelief Plus Test",
                null,
                "Paracetamol + Cetirizine",
                "500mg + 5mg",
                "MedCare Labs",
                "Allergy & Cold",
                "Capsule",
                "Multi-ingredient test medicine",
                new BigDecimal("45.00"),
                20,
                null,
                true,
                "TEST-MI-01",
                newExpiry,
                null,
                true
        ));
        assertThat(multiMed.ingredient()).isEqualTo("Paracetamol + Cetirizine");
        assertThat(multiMed.strength()).isEqualTo("500mg + 5mg");
        assertThat(multiMed.dosageForm()).isEqualTo("Capsule");
        assertThat(multiMed.prescriptionRequired()).isTrue();
        assertThat(multiMed.rxRequired()).isTrue();
        assertThat(multiMed.expiryDate()).isEqualTo(newExpiry);

        MedicineDtos.MedicineResponse updated = medicineService.update(multiMed.id(), new MedicineDtos.MedicineRequest(
                multiMed.name(),
                null,
                "Paracetamol + Phenylephrine",
                "500mg + 10mg",
                multiMed.manufacturer(),
                multiMed.category(),
                "Tablet",
                multiMed.description(),
                multiMed.price(),
                multiMed.stockQuantity(),
                null,
                false,
                multiMed.batchNumber(),
                newExpiry.plusMonths(2),
                null,
                true
        ));
        assertThat(updated.ingredient()).isEqualTo("Paracetamol + Phenylephrine");
        assertThat(updated.strength()).isEqualTo("500mg + 10mg");
        assertThat(updated.dosageForm()).isEqualTo("Tablet");
        assertThat(updated.prescriptionRequired()).isFalse();
        assertThat(updated.expiryDate()).isEqualTo(newExpiry.plusMonths(2));

        // 3. Place a pending (PLACED) order containing multi-ingredient Paracetamol + Phenylephrine
        cartService.clearCart(user.getId());
        cartService.addItem(user.getId(), new CartDtos.AddToCartRequest(updated.id(), 1));
        OrderDtos.OrderResponse placedOrder = orderService.placeOrder(
                user.getId(),
                new OrderDtos.PlaceOrderRequest(address.getId(), null, "COD")
        );

        // 4. Add a single-ingredient Paracetamol medicine (Calpol 500) to cart -> MUST detect overlap
        Medicine calpol = medicineRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(m -> m.getName().equalsIgnoreCase("Calpol 500"))
                .findFirst()
                .orElseThrow();
        cartService.addItem(user.getId(), new CartDtos.AddToCartRequest(calpol.getId(), 1));

        var overlapWhilePending = ingredientOverlapService.checkCartAgainstActiveOrders(user.getId());
        assertThat(overlapWhilePending.hasOverlap()).isTrue();
        assertThat(overlapWhilePending.warnings())
                .anyMatch(w -> w.existingOrderId().equals(placedOrder.id())
                        && w.ingredient().equalsIgnoreCase("Paracetamol")
                        && w.existingOrderStatus() == OrderStatus.PLACED);

        // 5. Confirm the order -> STILL warns on CONFIRMED
        orderService.updateStatus(placedOrder.id(), OrderStatus.CONFIRMED);
        var overlapWhileConfirmed = ingredientOverlapService.checkCartAgainstActiveOrders(user.getId());
        assertThat(overlapWhileConfirmed.hasOverlap()).isTrue();
        assertThat(overlapWhileConfirmed.warnings())
                .anyMatch(w -> w.existingOrderId().equals(placedOrder.id())
                        && w.existingOrderStatus() == OrderStatus.CONFIRMED);

        // 6. Cancel the order -> MUST NO LONGER warn
        orderService.cancelOrder(user.getId(), placedOrder.id(), false);
        var overlapAfterCancel = ingredientOverlapService.checkCartAgainstActiveOrders(user.getId());
        assertThat(overlapAfterCancel.warnings())
                .noneMatch(w -> w.existingOrderId().equals(placedOrder.id()));

        cartService.clearCart(user.getId());
    }

    @Test
    void prescriptionSecurityUnclearMarkingAndApprovalGateWork() throws Exception {
        var user = userRepository.findByEmailIgnoreCase("user@medcare.local").orElseThrow();
        var address = addressRepository.findByUserIdOrderByIdDesc(user.getId()).getFirst();

        // 1. Magic-byte check rejects spoofed file pretending to be PNG
        MockMultipartFile spoofed = new MockMultipartFile(
                "file", "fake.png", "image/png", "not-a-real-png-file".getBytes(StandardCharsets.UTF_8)
        );
        assertThatThrownBy(() -> fileStorageService.storePrescription(spoofed))
                .isInstanceOf(BadRequestException.class);

        // 2. Valid minimal PNG header stores securely in private directory (not public /uploads/**)
        byte[] validPng = new byte[] {
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        MockMultipartFile realPng = new MockMultipartFile("image", "azee_prescription.png", "image/png", validPng);
        PrescriptionDtos.PrescriptionScanResponse scan = prescriptionScannerService.scan(user.getId(), realPng);

        assertThat(scan.prescription().fileUrl())
                .isEqualTo("/api/prescriptions/" + scan.prescription().id() + "/file");
        // In fallback mode strength/quantity are NEVER guessed
        assertThat(scan.hasUnclearValues()).isTrue();
        assertThat(scan.extractedMedicines())
                .anyMatch(item -> item.unclear()
                        && "UNCLEAR".equals(item.strength())
                        && "UNCLEAR".equals(item.quantity()));

        // 3. Private prescription file requires authentication
        mockMvc.perform(get("/api/prescriptions/" + scan.prescription().id() + "/file"))
                .andExpect(status().isUnauthorized());

        // 4. Rx order must stay pending (PLACED) until pharmacist approves or rejects
        Medicine rxMed = medicineRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(m -> m.isRxRequired() && m.getStockQuantity() >= 3)
                .findFirst()
                .orElseThrow();
        int initialStock = rxMed.getStockQuantity();

        cartService.clearCart(user.getId());
        cartService.addItem(user.getId(), new CartDtos.AddToCartRequest(rxMed.getId(), 1));
        OrderDtos.OrderResponse rxOrder = orderService.placeOrder(
                user.getId(),
                new OrderDtos.PlaceOrderRequest(address.getId(), scan.prescription().id(), "COD")
        );
        assertThat(rxOrder.status()).isEqualTo(OrderStatus.PLACED);
        assertThat(rxOrder.requiresRxApproval()).isTrue();

        // Attempting to confirm or ship before pharmacist approval MUST be rejected
        assertThatThrownBy(() -> orderService.updateStatus(rxOrder.id(), OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("pending");

        // Pharmacist rejects -> linked order automatically cancels and restores stock
        prescriptionService.review(
                scan.prescription().id(),
                new PrescriptionDtos.ReviewPrescriptionRequest(false, "Strength unclear on photo")
        );
        assertThat(orderService.getOrderForUser(user.getId(), rxOrder.id(), false).status())
                .isEqualTo(OrderStatus.CANCELLED);
        assertThat(medicineRepository.findById(rxMed.getId()).orElseThrow().getStockQuantity())
                .isEqualTo(initialStock);

        // Clean path: new valid prescription approved by pharmacist -> advances linked order to CONFIRMED
        MockMultipartFile realPng2 = new MockMultipartFile("image", "valid_rx.png", "image/png", validPng);
        var rx2 = prescriptionService.upload(user.getId(), realPng2, "Ready for review");
        cartService.addItem(user.getId(), new CartDtos.AddToCartRequest(rxMed.getId(), 1));
        OrderDtos.OrderResponse rxOrder2 = orderService.placeOrder(
                user.getId(),
                new OrderDtos.PlaceOrderRequest(address.getId(), rx2.id(), "COD")
        );
        prescriptionService.review(
                rx2.id(),
                new PrescriptionDtos.ReviewPrescriptionRequest(true, "Verified")
        );
        assertThat(orderService.getOrderForUser(user.getId(), rxOrder2.id(), false).status())
                .isEqualTo(OrderStatus.CONFIRMED);
        orderService.cancelOrder(user.getId(), rxOrder2.id(), false);
    }

    @Test
    void strictDatabaseSubstitutesRequireExactMatchAndPharmacistApproval() {
        var user = userRepository.findByEmailIgnoreCase("user@medcare.local").orElseThrow();
        var address = addressRepository.findByUserIdOrderByIdDesc(user.getId()).getFirst();

        MedicineDtos.MedicineResponse brand = medicineService.create(new MedicineDtos.MedicineRequest(
                "SubBrand 500", null, "LevocetirizineTest", "10mg", "BrandCo", "Allergy & Cold", "Tablet",
                "Original brand", new BigDecimal("50.00"), 10, false, false, "SUB-B1",
                LocalDate.now().plusMonths(12), null, true
        ));
        // Valid: cheaper, in-stock, unexpired, exact same ingredient/strength/dosageForm
        MedicineDtos.MedicineResponse validSub = medicineService.create(new MedicineDtos.MedicineRequest(
                "SubGeneric Valid", null, "levocetirizinetest", "10mg", "GenCo", "Allergy & Cold", "tablet",
                "Valid cheaper substitute", new BigDecimal("25.00"), 15, false, false, "SUB-G1",
                LocalDate.now().plusMonths(10), null, true
        ));
        // Excluded: expired
        medicineService.create(new MedicineDtos.MedicineRequest(
                "SubExpired", null, "LevocetirizineTest", "10mg", "GenCo", "Allergy & Cold", "Tablet",
                "Expired", new BigDecimal("15.00"), 10, false, false, "SUB-EXP",
                LocalDate.now().minusDays(2), null, true
        ));
        // Excluded: out of stock
        medicineService.create(new MedicineDtos.MedicineRequest(
                "SubOOS", null, "LevocetirizineTest", "10mg", "GenCo", "Allergy & Cold", "Tablet",
                "Out of stock", new BigDecimal("15.00"), 0, false, false, "SUB-OOS",
                LocalDate.now().plusMonths(10), null, true
        ));
        // Excluded: more expensive
        medicineService.create(new MedicineDtos.MedicineRequest(
                "SubExpensive", null, "LevocetirizineTest", "10mg", "GenCo", "Allergy & Cold", "Tablet",
                "Pricier", new BigDecimal("60.00"), 10, false, false, "SUB-HI",
                LocalDate.now().plusMonths(10), null, true
        ));
        // Excluded: different strength
        medicineService.create(new MedicineDtos.MedicineRequest(
                "SubDiffStrength", null, "LevocetirizineTest", "5mg", "GenCo", "Allergy & Cold", "Tablet",
                "Different strength", new BigDecimal("12.00"), 10, false, false, "SUB-STR",
                LocalDate.now().plusMonths(10), null, true
        ));
        // Excluded: different dosage form
        medicineService.create(new MedicineDtos.MedicineRequest(
                "SubDiffForm", null, "LevocetirizineTest", "10mg", "GenCo", "Allergy & Cold", "Syrup",
                "Different dosage form", new BigDecimal("12.00"), 10, false, false, "SUB-FRM",
                LocalDate.now().plusMonths(10), null, true
        ));

        MedicineDtos.SubstituteResponse subRes = medicineService.findSubstitutes(brand.id());
        assertThat(subRes.requiresPharmacistApproval()).isTrue();
        assertThat(subRes.substitutes()).extracting(MedicineDtos.MedicineResponse::name)
                .containsExactly("SubGeneric Valid");

        // Adding as substitution forces pharmacist approval before order can advance
        cartService.clearCart(user.getId());
        cartService.addItem(user.getId(), new CartDtos.AddToCartRequest(validSub.id(), 1, brand.id()));
        OrderDtos.OrderResponse subOrder = orderService.placeOrder(
                user.getId(), new OrderDtos.PlaceOrderRequest(address.getId(), null, "COD")
        );
        assertThat(subOrder.requiresSubstitutionApproval()).isTrue();
        assertThat(subOrder.status()).isEqualTo(OrderStatus.PLACED);

        assertThatThrownBy(() -> orderService.updateStatus(subOrder.id(), OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("substitution");

        // Pharmacist approves -> advances to CONFIRMED
        OrderDtos.OrderResponse approvedOrder = orderService.reviewSubstitution(
                subOrder.id(), new OrderDtos.ReviewSubstitutionRequest(true, "Exact match approved")
        );
        assertThat(approvedOrder.substitutionApproved()).isTrue();
        assertThat(approvedOrder.status()).isEqualTo(OrderStatus.CONFIRMED);
        orderService.cancelOrder(user.getId(), subOrder.id(), false);

        // Rejection cancels & restores stock
        cartService.addItem(user.getId(), new CartDtos.AddToCartRequest(validSub.id(), 2, brand.id()));
        int stockBefore = medicineRepository.findById(validSub.id()).orElseThrow().getStockQuantity();
        OrderDtos.OrderResponse subOrder2 = orderService.placeOrder(
                user.getId(), new OrderDtos.PlaceOrderRequest(address.getId(), null, "COD")
        );
        OrderDtos.OrderResponse rejected = orderService.reviewSubstitution(
                subOrder2.id(), new OrderDtos.ReviewSubstitutionRequest(false, "Rejected by pharmacist")
        );
        assertThat(rejected.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(medicineRepository.findById(validSub.id()).orElseThrow().getStockQuantity())
                .isEqualTo(stockBefore);
    }

    @Test
    void interactionTableStartsEmptyNeverClaimsSafeAndSendsSeriousMatchesToPharmacist() {
        var user = userRepository.findByEmailIgnoreCase("user@medcare.local").orElseThrow();
        var address = addressRepository.findByUserIdOrderByIdDesc(user.getId()).getFirst();

        // 1. Table starts completely empty (zero invented data seeded)
        assertThat(interactionRepository.count()).isZero();

        // 2. Unmatched check NEVER tells users an order is safe
        var emptyCheck = interactionCheckService.checkMedicinesAndActiveOrders(
                user.getId(),
                medicineRepository.findByActiveTrueOrderByNameAsc().stream().limit(2).toList()
        );
        assertThat(emptyCheck.hasMatches()).isFalse();
        assertThat(emptyCheck.totalRulesChecked()).isZero();
        assertThat(emptyCheck.notice().toLowerCase()).contains("does not mean");
        assertThat(emptyCheck.notice().toLowerCase()).contains("safe");

        // 3. Admin adds a verified HIGH severity pair using isolated test ingredient names
        MedicineDtos.MedicineResponse medA = medicineService.create(new MedicineDtos.MedicineRequest(
                "IxTestMedA", null, "TestIngAlpha", "10mg", "LabA", "Vitamins", "Tablet",
                "Test A", new BigDecimal("20.00"), 20, false, false, "IX-A",
                LocalDate.now().plusMonths(12), null, true
        ));
        MedicineDtos.MedicineResponse medB = medicineService.create(new MedicineDtos.MedicineRequest(
                "IxTestMedB", null, "TestIngBeta + TestIngGamma", "5mg + 5mg", "LabB", "Vitamins", "Tablet",
                "Test B multi-ingredient", new BigDecimal("25.00"), 20, false, false, "IX-B",
                LocalDate.now().plusMonths(12), null, true
        ));

        // Entered in reverse order (Beta, Alpha) to verify canonical pair handling
        var savedRule = interactionCheckService.create(new InteractionDtos.InteractionRequest(
                "TestIngBeta",
                "TestIngAlpha",
                InteractionSeverity.HIGH,
                "Test verified warning entered by admin",
                "Test Verified Source Ref #1",
                true
        ));
        assertThat(savedRule.serious()).isTrue();

        // 4. Order with both ingredients triggers pharmacist review and stays PLACED
        cartService.clearCart(user.getId());
        cartService.addItem(user.getId(), new CartDtos.AddToCartRequest(medA.id(), 1));
        cartService.addItem(user.getId(), new CartDtos.AddToCartRequest(medB.id(), 1));
        OrderDtos.OrderResponse flagged = orderService.placeOrder(
                user.getId(), new OrderDtos.PlaceOrderRequest(address.getId(), null, "COD")
        );
        assertThat(flagged.requiresInteractionReview()).isTrue();
        assertThat(flagged.status()).isEqualTo(OrderStatus.PLACED);
        assertThat(flagged.interactionSummary()).contains("Test Verified Source Ref #1");

        // Cannot advance past PLACED until pharmacist reviews
        assertThatThrownBy(() -> orderService.updateStatus(flagged.id(), OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("interaction");

        // Pharmacist approves -> advances to CONFIRMED
        OrderDtos.OrderResponse approved = orderService.reviewInteraction(
                flagged.id(), new OrderDtos.ReviewInteractionRequest(true, "Verified with doctor")
        );
        assertThat(approved.interactionApproved()).isTrue();
        assertThat(approved.status()).isEqualTo(OrderStatus.CONFIRMED);
        orderService.cancelOrder(user.getId(), flagged.id(), false);

        // Clean up test rule so table remains empty
        interactionCheckService.delete(savedRule.id());
        assertThat(interactionRepository.count()).isZero();
    }

    @Test
    void inventoryAlertsEstimateDaysLeftExcludingCancelledAndHandleNoData() {
        var user = userRepository.findByEmailIgnoreCase("user@medcare.local").orElseThrow();
        var address = addressRepository.findByUserIdOrderByIdDesc(user.getId()).getFirst();

        // Expired medicine
        MedicineDtos.MedicineResponse expiredMed = medicineService.create(new MedicineDtos.MedicineRequest(
                "AlertExpiredTest", null, "TestExpIng", "10mg", "Lab", "Vitamins", "Tablet",
                "Already expired", new BigDecimal("10.00"), 5, false, false, "EXP-T1",
                LocalDate.now().minusDays(5), null, true
        ));

        // Low-stock medicine WITH non-cancelled + cancelled sales in last 30 days
        MedicineDtos.MedicineResponse usageMed = medicineService.create(new MedicineDtos.MedicineRequest(
                "AlertUsageTest", null, "TestUseIng", "10mg", "Lab", "Vitamins", "Tablet",
                "Active usage", new BigDecimal("15.00"), 19, false, false, "USE-T1",
                LocalDate.now().plusDays(20), null, true
        ));

        // Place valid order for 6 units -> remaining stock = 13 -> avg = 0.2/day -> 65 days left? Wait:
        // Let's place 1 valid order for 6 units + 1 CANCELLED order for 5 units (cancelled MUST be excluded)
        cartService.clearCart(user.getId());
        cartService.addItem(user.getId(), new CartDtos.AddToCartRequest(usageMed.id(), 6));
        OrderDtos.OrderResponse activeOrder = orderService.placeOrder(
                user.getId(), new OrderDtos.PlaceOrderRequest(address.getId(), null, "COD")
        );
        assertThat(activeOrder.status()).isEqualTo(OrderStatus.PLACED);

        cartService.addItem(user.getId(), new CartDtos.AddToCartRequest(usageMed.id(), 5));
        OrderDtos.OrderResponse cancelledOrder = orderService.placeOrder(
                user.getId(), new OrderDtos.PlaceOrderRequest(address.getId(), null, "COD")
        );
        orderService.cancelOrder(user.getId(), cancelledOrder.id(), false);

        // Current stock after cancel restoration = 19 - 6 = 13; soldLast30Days = 6 (cancelled excluded!)
        // avgDaily = 6 / 30 = 0.2/day -> floor(13 / 0.2) = 65 days
        var alerts = inventoryAlertService.getAlerts(15, 60);

        assertThat(alerts.expired())
                .anyMatch(i -> i.id().equals(expiredMed.id())
                        && i.daysUntilExpiry() < 0
                        && "not enough data".equals(i.daysOfStockLeftLabel())
                        && i.estimatedDaysLeft() == null);

        assertThat(alerts.expiringSoon())
                .anyMatch(i -> i.id().equals(usageMed.id())
                        && i.unitsSoldLast30Days() == 6L
                        && i.stockQuantity() == 13
                        && Integer.valueOf(65).equals(i.estimatedDaysLeft()));

        assertThat(alerts.lowStock())
                .anyMatch(i -> i.id().equals(usageMed.id())
                        && "65 days".equals(i.daysOfStockLeftLabel()));

        orderService.cancelOrder(user.getId(), activeOrder.id(), false);
    }

    @Test
    void medicineSearchFiltersByNameCategoryPriceAndPaginatesServerSide() throws Exception {
        // Page 0, size 5 sorted by price ascending
        var page0 = medicineService.searchPaged(null, null, null, null, null, false, 0, 5, "price", "asc");
        assertThat(page0.content()).hasSize(5);
        assertThat(page0.page()).isZero();
        assertThat(page0.size()).isEqualTo(5);
        assertThat(page0.totalElements()).isGreaterThanOrEqualTo(20);
        assertThat(page0.totalPages()).isGreaterThanOrEqualTo(4);
        assertThat(page0.first()).isTrue();
        assertThat(page0.last()).isFalse();
        assertThat(page0.content().getFirst().price())
                .isLessThanOrEqualTo(page0.content().getLast().price());

        // Filter by category + price range
        var filtered = medicineService.searchPaged(
                null, "Pain & Fever", new BigDecimal("20.00"), new BigDecimal("30.00"), null, false, 0, 10, "name", "asc"
        );
        assertThat(filtered.content()).isNotEmpty();
        assertThat(filtered.content()).allSatisfy(m -> {
            assertThat(m.category()).isEqualTo("Pain & Fever");
            assertThat(m.price()).isBetween(new BigDecimal("20.00"), new BigDecimal("30.00"));
        });

        // Search by name
        var byName = medicineService.searchPaged("Azee", null, null, null, null, false, 0, 10, "name", "asc");
        assertThat(byName.content()).extracting(MedicineDtos.MedicineResponse::name).contains("Azee 500");

        // Invalid price range throws 400 BadRequestException
        assertThatThrownBy(() -> medicineService.searchPaged(
                null, null, new BigDecimal("100.00"), new BigDecimal("10.00"), null, false, 0, 8, "name", "asc"
        )).isInstanceOf(BadRequestException.class);

        // HTTP endpoint responds publicly with pagination JSON
        mockMvc.perform(get("/api/medicines/page")
                        .param("category", "Antibiotics")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.content").isArray());
    }
}
