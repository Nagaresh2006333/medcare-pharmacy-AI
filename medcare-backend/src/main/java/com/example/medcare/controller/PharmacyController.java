package com.example.medcare.controller;

import com.example.medcare.dto.*;
import com.example.medcare.entity.Prescription;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.service.FileStorageService;
import com.example.medcare.service.OrderBillPdfService;
import com.example.medcare.service.PharmacyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class PharmacyController {

    private final PharmacyService pharmacyService;
    private final OrderBillPdfService orderBillPdfService;
    private final FileStorageService fileStorageService;

    /** Public list of active, approved pharmacies for the storefront. */
    @GetMapping("/api/pharmacies")
    public List<PharmacyDtos.PharmacySummary> listPublicPharmacies() {
        return pharmacyService.listActiveApprovedPublic();
    }

    // ---------- Pharmacist-only endpoints (/api/pharmacy/**) ----------

    @GetMapping("/api/pharmacy/dashboard")
    public PharmacyDtos.PharmacyDashboardResponse dashboard(@AuthenticationPrincipal CustomUserDetails user) {
        return pharmacyService.getDashboard(user.getPharmacyId());
    }

    @GetMapping("/api/pharmacy/medicines")
    public List<MedicineDtos.MedicineResponse> listMedicines(@AuthenticationPrincipal CustomUserDetails user) {
        return pharmacyService.listMedicines(user.getPharmacyId());
    }

    @PostMapping("/api/pharmacy/medicines")
    public ResponseEntity<MedicineDtos.MedicineResponse> createMedicine(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody MedicineDtos.MedicineRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pharmacyService.createMedicine(user.getPharmacyId(), request));
    }

    @PutMapping("/api/pharmacy/medicines/{id}")
    public MedicineDtos.MedicineResponse updateMedicine(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @Valid @RequestBody MedicineDtos.MedicineRequest request) {
        return pharmacyService.updateMedicine(user.getPharmacyId(), id, request);
    }

    public record StockAdjustmentRequest(Integer stockQuantity, Integer delta, String reason) {}

    @PatchMapping("/api/pharmacy/medicines/{id}/stock")
    public MedicineDtos.MedicineResponse adjustStock(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @RequestBody StockAdjustmentRequest request) {
        return pharmacyService.adjustStock(
                user.getPharmacyId(), id, request.stockQuantity(), request.delta(), request.reason());
    }

    @PostMapping(value = "/api/pharmacy/medicines/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MedicineDtos.MedicineResponse uploadMedicineImage(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @RequestParam("image") MultipartFile image) {
        return pharmacyService.uploadMedicineImage(user.getPharmacyId(), id, image);
    }

    @DeleteMapping("/api/pharmacy/medicines/{id}")
    public ResponseEntity<Void> deleteMedicine(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        pharmacyService.softDeleteMedicine(user.getPharmacyId(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/pharmacy/orders")
    public List<OrderDtos.OrderResponse> listOrders(@AuthenticationPrincipal CustomUserDetails user) {
        return pharmacyService.listOrders(user.getPharmacyId());
    }

    @GetMapping("/api/pharmacy/orders/{id}/bill")
    public ResponseEntity<byte[]> downloadOrderBill(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        OrderDtos.OrderResponse order = pharmacyService.getOrderForPharmacy(user.getPharmacyId(), id);
        byte[] pdf = orderBillPdfService.generateBillPdf(order);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"medcare-bill-order-" + order.id() + ".pdf\"")
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store, max-age=0")
                .body(pdf);
    }

    @PutMapping("/api/pharmacy/orders/{id}/status")
    public OrderDtos.OrderResponse updateOrderStatus(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @Valid @RequestBody OrderDtos.UpdateOrderStatusRequest request) {
        return pharmacyService.updateOrderStatus(user.getPharmacyId(), id, request.status());
    }

    @PutMapping("/api/pharmacy/orders/{id}/substitution-review")
    public OrderDtos.OrderResponse reviewSubstitution(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @Valid @RequestBody OrderDtos.ReviewSubstitutionRequest request) {
        return pharmacyService.reviewSubstitution(user.getPharmacyId(), id, request);
    }

    @PutMapping("/api/pharmacy/orders/{id}/interaction-review")
    public OrderDtos.OrderResponse reviewInteraction(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @Valid @RequestBody OrderDtos.ReviewInteractionRequest request) {
        return pharmacyService.reviewInteraction(user.getPharmacyId(), id, request);
    }

    @GetMapping("/api/pharmacy/prescriptions")
    public List<PrescriptionDtos.PrescriptionResponse> listPrescriptions(
            @AuthenticationPrincipal CustomUserDetails user) {
        return pharmacyService.listPrescriptions(user.getPharmacyId());
    }

    @GetMapping("/api/pharmacy/prescriptions/{id}/file")
    public ResponseEntity<Resource> viewPrescriptionFile(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        Prescription rx = pharmacyService.getPrescriptionEntityForPharmacy(user.getPharmacyId(), id);
        java.nio.file.Path filePath = fileStorageService.resolveSafePrescriptionPath(rx.getStoredFileName());
        if (!java.nio.file.Files.exists(filePath)) {
            throw new com.example.medcare.exception.ResourceNotFoundException("Prescription file not found");
        }
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        try {
            if (rx.getContentType() != null && !rx.getContentType().isBlank()) {
                mediaType = MediaType.parseMediaType(rx.getContentType());
            }
        } catch (Exception ignored) {
            // keep default octet-stream
        }
        org.springframework.http.ContentDisposition disposition = org.springframework.http.ContentDisposition.inline()
                .filename(rx.getOriginalFileName(), java.nio.charset.StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store, max-age=0")
                .body(new org.springframework.core.io.FileSystemResource(filePath));
    }

    @PutMapping("/api/pharmacy/prescriptions/{id}/review")
    public PrescriptionDtos.PrescriptionResponse reviewPrescription(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @Valid @RequestBody PrescriptionDtos.ReviewPrescriptionRequest request) {
        return pharmacyService.reviewPrescription(user.getPharmacyId(), id, request);
    }
}
