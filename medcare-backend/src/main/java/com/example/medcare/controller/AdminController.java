package com.example.medcare.controller;

import com.example.medcare.dto.*;
import com.example.medcare.service.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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
    private final PharmacyService pharmacyService;

    @GetMapping("/pharmacies")
    public List<PharmacyDtos.PharmacyResponse> listPharmacies() {
        return pharmacyService.listAllAdmin();
    }

    @PostMapping("/pharmacies")
    public ResponseEntity<PharmacyDtos.PharmacyResponse> createPharmacy(
            @Valid @RequestBody PharmacyDtos.CreatePharmacyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pharmacyService.createPharmacyWithPharmacist(request));
    }

    @PutMapping("/pharmacies/{id}/approval")
    public PharmacyDtos.PharmacyResponse updatePharmacyApproval(
            @PathVariable Long id,
            @Valid @RequestBody PharmacyDtos.ApprovalRequest request) {
        return pharmacyService.updateApproval(id, request);
    }

    @PostMapping("/pharmacies/{id}/pharmacists")
    public ResponseEntity<UserDtos.UserResponse> addPharmacist(
            @PathVariable Long id,
            @Valid @RequestBody PharmacyDtos.AddPharmacistRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pharmacyService.addPharmacistToPharmacy(id, request));
    }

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

    @GetMapping("/orders")
    public List<OrderDtos.OrderResponse> listOrders() {
        return orderService.listAllAdmin();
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

    @GetMapping("/users")
    public List<UserDtos.UserResponse> listUsers() {
        return userService.listAll();
    }
}
