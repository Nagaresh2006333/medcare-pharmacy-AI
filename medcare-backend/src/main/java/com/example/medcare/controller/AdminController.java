package com.example.medcare.controller;

import com.example.medcare.dto.*;
import com.example.medcare.service.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final DashboardService dashboardService;
    private final MedicineService medicineService;
    private final OrderService orderService;
    private final PrescriptionService prescriptionService;
    private final UserService userService;
    private final InteractionCheckService interactionCheckService;
    private final InventoryAlertService inventoryAlertService;
    private final AuditLogService auditLogService;

    @GetMapping("/audit-logs")
    public AuditLogDtos.AuditLogPageResponse auditLogs(
            @RequestParam(required = false) com.example.medcare.entity.AuditAction action,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return auditLogService.search(action, entityType, q, page, size);
    }

    @GetMapping("/inventory-alerts")
    public InventoryAlertDtos.InventoryAlertsResponse inventoryAlerts(
            @RequestParam(defaultValue = "10") int lowStockThreshold,
            @RequestParam(defaultValue = "60") int expiringDays) {
        return inventoryAlertService.getAlerts(lowStockThreshold, expiringDays);
    }

    @GetMapping("/dashboard")
    public DashboardDtos.AdminDashboardResponse dashboard() {
        return dashboardService.getAdminDashboard();
    }

    @GetMapping("/medicines")
    public List<MedicineDtos.MedicineResponse> listMedicines() {
        return medicineService.listAllAdmin();
    }

    @PostMapping("/medicines")
    public ResponseEntity<MedicineDtos.MedicineResponse> createMedicine(
            @Valid @RequestBody MedicineDtos.MedicineRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(medicineService.create(request));
    }

    @PutMapping("/medicines/{id}")
    public MedicineDtos.MedicineResponse updateMedicine(
            @PathVariable Long id,
            @Valid @RequestBody MedicineDtos.MedicineRequest request) {
        return medicineService.update(id, request);
    }

    @PostMapping(value = "/medicines/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MedicineDtos.MedicineResponse uploadMedicineImage(
            @PathVariable Long id,
            @RequestParam("image") MultipartFile image) {
        return medicineService.uploadImage(id, image);
    }

    @DeleteMapping("/medicines/{id}")
    public ResponseEntity<Void> deleteMedicine(@PathVariable Long id) {
        medicineService.softDelete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/orders")
    public List<OrderDtos.OrderResponse> listOrders() {
        return orderService.listAllAdmin();
    }

    @PutMapping("/orders/{id}/status")
    public OrderDtos.OrderResponse updateOrderStatus(
            @PathVariable Long id,
            @Valid @RequestBody OrderDtos.UpdateOrderStatusRequest request) {
        return orderService.updateStatus(id, request.status());
    }

    @PutMapping("/orders/{id}/substitution-review")
    public OrderDtos.OrderResponse reviewSubstitution(
            @PathVariable Long id,
            @Valid @RequestBody OrderDtos.ReviewSubstitutionRequest request) {
        return orderService.reviewSubstitution(id, request);
    }

    @PutMapping("/orders/{id}/interaction-review")
    public OrderDtos.OrderResponse reviewInteraction(
            @PathVariable Long id,
            @Valid @RequestBody OrderDtos.ReviewInteractionRequest request) {
        return orderService.reviewInteraction(id, request);
    }

    @GetMapping("/interactions")
    public List<InteractionDtos.InteractionResponse> listInteractions() {
        return interactionCheckService.listAllAdmin();
    }

    @PostMapping("/interactions")
    public ResponseEntity<InteractionDtos.InteractionResponse> createInteraction(
            @Valid @RequestBody InteractionDtos.InteractionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(interactionCheckService.create(request));
    }

    @PutMapping("/interactions/{id}")
    public InteractionDtos.InteractionResponse updateInteraction(
            @PathVariable Long id,
            @Valid @RequestBody InteractionDtos.InteractionRequest request) {
        return interactionCheckService.update(id, request);
    }

    @DeleteMapping("/interactions/{id}")
    public ResponseEntity<Void> deleteInteraction(@PathVariable Long id) {
        interactionCheckService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/prescriptions")
    public List<PrescriptionDtos.PrescriptionResponse> listPrescriptions() {
        return prescriptionService.listAllAdmin();
    }

    @PutMapping("/prescriptions/{id}/review")
    public PrescriptionDtos.PrescriptionResponse reviewPrescription(
            @PathVariable Long id,
            @Valid @RequestBody PrescriptionDtos.ReviewPrescriptionRequest request) {
        return prescriptionService.review(id, request);
    }

    @GetMapping("/users")
    public List<UserDtos.UserResponse> listUsers() {
        return userService.listAll();
    }
}
