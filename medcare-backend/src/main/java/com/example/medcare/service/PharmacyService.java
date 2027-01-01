package com.example.medcare.service;

import com.example.medcare.dto.*;
import com.example.medcare.entity.*;
import com.example.medcare.exception.ApiException;
import com.example.medcare.exception.BadRequestException;
import com.example.medcare.exception.ResourceNotFoundException;
import com.example.medcare.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PharmacyService {

    private static final int LOW_STOCK_THRESHOLD = 10;
    private static final int EXPIRING_DAYS = 60;

    private final PharmacyRepository pharmacyRepository;
    private final UserRepository userRepository;
    private final MedicineRepository medicineRepository;
    private final OrderRepository orderRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PasswordEncoder passwordEncoder;
    private final MedicineService medicineService;
    private final OrderService orderService;
    private final PrescriptionService prescriptionService;
    private final AuditLogService auditLogService;

    // ---------- Public listing ----------

    @Transactional(readOnly = true)
    public List<PharmacyDtos.PharmacySummary> listActiveApprovedPublic() {
        return pharmacyRepository.findByActiveTrueAndApprovedTrueOrderByNameAsc()
                .stream()
                .map(PharmacyDtos.PharmacySummary::from)
                .toList();
    }

    // ---------- Admin management ----------

    @Transactional(readOnly = true)
    public List<PharmacyDtos.PharmacyResponse> listAllAdmin() {
        return pharmacyRepository.findAllByOrderByIdDesc().stream()
                .map(p -> PharmacyDtos.PharmacyResponse.from(
                        p,
                        medicineRepository.countByPharmacyId(p.getId()),
                        userRepository.countByPharmacyId(p.getId())
                ))
                .toList();
    }

    @Transactional
    public PharmacyDtos.PharmacyResponse createPharmacyWithPharmacist(PharmacyDtos.CreatePharmacyRequest req) {
        String license = req.licenseNumber().trim();
        if (pharmacyRepository.existsByLicenseNumberIgnoreCase(license)) {
            throw new BadRequestException("A pharmacy with license number '" + license + "' already exists");
        }
        String email = req.pharmacistEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("An account with email '" + email + "' already exists");
        }

        Pharmacy pharmacy = Pharmacy.builder()
                .name(req.name().trim())
                .licenseNumber(license)
                .phone(blankToNull(req.phone()))
                .address(blankToNull(req.address()))
                .city(blankToNull(req.city()))
                .state(blankToNull(req.state()))
                .pincode(blankToNull(req.pincode()))
                .approved(req.approved() == null || req.approved())
                .active(true)
                .build();
        Pharmacy savedPharmacy = pharmacyRepository.save(pharmacy);

        User pharmacist = User.builder()
                .name(req.pharmacistName().trim())
                .email(email)
                .password(passwordEncoder.encode(req.pharmacistPassword()))
                .role(Role.ROLE_PHARMACIST)
                .pharmacy(savedPharmacy)
                .build();
        userRepository.save(pharmacist);

        return PharmacyDtos.PharmacyResponse.from(savedPharmacy, 0, 1);
    }

    @Transactional
    public UserDtos.UserResponse addPharmacistToPharmacy(Long pharmacyId, PharmacyDtos.AddPharmacistRequest req) {
        Pharmacy pharmacy = pharmacyRepository.findById(pharmacyId)
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy not found: " + pharmacyId));
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("An account with email '" + email + "' already exists");
        }

        User pharmacist = User.builder()
                .name(req.name().trim())
                .email(email)
                .password(passwordEncoder.encode(req.password()))
                .role(Role.ROLE_PHARMACIST)
                .pharmacy(pharmacy)
                .build();
        return UserDtos.UserResponse.from(userRepository.save(pharmacist));
    }

    @Transactional
    public PharmacyDtos.PharmacyResponse updateApproval(Long pharmacyId, PharmacyDtos.ApprovalRequest req) {
        Pharmacy pharmacy = pharmacyRepository.findById(pharmacyId)
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy not found: " + pharmacyId));
        pharmacy.setApproved(req.approved());
        if (req.active() != null) {
            pharmacy.setActive(req.active());
        }
        Pharmacy saved = pharmacyRepository.save(pharmacy);
        return PharmacyDtos.PharmacyResponse.from(
                saved,
                medicineRepository.countByPharmacyId(saved.getId()),
                userRepository.countByPharmacyId(saved.getId())
        );
    }

    // ---------- Pharmacist-scoped operations ----------

    @Transactional(readOnly = true)
    public PharmacyDtos.PharmacyDashboardResponse getDashboard(Long pharmacyId) {
        Pharmacy pharmacy = requirePharmacy(pharmacyId);
        LocalDate expiringCutoff = LocalDate.now().plusDays(EXPIRING_DAYS);

        List<MedicineDtos.MedicineResponse> lowStock = medicineRepository
                .findByPharmacyIdAndActiveTrueAndStockQuantityLessThanEqualOrderByStockQuantityAsc(
                        pharmacyId, LOW_STOCK_THRESHOLD)
                .stream().map(MedicineDtos.MedicineResponse::from).toList();

        List<MedicineDtos.MedicineResponse> expiringSoon = medicineRepository
                .findByPharmacyIdAndActiveTrueAndExpiryDateLessThanEqualOrderByExpiryDateAsc(
                        pharmacyId, expiringCutoff)
                .stream().map(MedicineDtos.MedicineResponse::from).toList();

        long pendingRx = prescriptionRepository.findPrescriptionsForPharmacy(pharmacyId).stream()
                .filter(p -> !p.isReviewed())
                .count();

        return new PharmacyDtos.PharmacyDashboardResponse(
                PharmacyDtos.PharmacySummary.from(pharmacy),
                medicineRepository.countByPharmacyIdAndActiveTrue(pharmacyId),
                lowStock.size(),
                expiringSoon.size(),
                orderRepository.countOrdersForPharmacy(pharmacyId),
                pendingRx,
                lowStock,
                expiringSoon
        );
    }

    @Transactional(readOnly = true)
    public List<MedicineDtos.MedicineResponse> listMedicines(Long pharmacyId) {
        requirePharmacy(pharmacyId);
        return medicineRepository.findByPharmacyIdOrderByIdDesc(pharmacyId)
                .stream().map(MedicineDtos.MedicineResponse::from).toList();
    }

    @Transactional
    public MedicineDtos.MedicineResponse createMedicine(Long pharmacyId, MedicineDtos.MedicineRequest req) {
        Pharmacy pharmacy = requireApprovedActivePharmacy(pharmacyId);
        MedicineDtos.MedicineResponse created = medicineService.create(req);
        Medicine med = medicineRepository.findById(created.id())
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found"));
        med.setPharmacy(pharmacy);
        return MedicineDtos.MedicineResponse.from(medicineRepository.save(med));
    }

    @Transactional
    public MedicineDtos.MedicineResponse updateMedicine(Long pharmacyId, Long medId, MedicineDtos.MedicineRequest req) {
        requireApprovedActivePharmacy(pharmacyId);
        assertMedicineOwnedByPharmacy(pharmacyId, medId);
        return medicineService.update(medId, req);
    }

    @Transactional
    public MedicineDtos.MedicineResponse adjustStock(Long pharmacyId, Long medId, Integer stockQuantity, Integer delta, String reason) {
        requireApprovedActivePharmacy(pharmacyId);
        assertMedicineOwnedByPharmacy(pharmacyId, medId);
        Medicine med = medicineRepository.findByIdForUpdate(medId)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found: " + medId));
        int prevStock = med.getStockQuantity();
        int nextStock;
        if (stockQuantity != null) {
            nextStock = stockQuantity;
        } else if (delta != null) {
            nextStock = prevStock + delta;
        } else {
            throw new BadRequestException("Provide either stockQuantity or delta to alter stock.");
        }
        if (nextStock < 0) {
            throw new BadRequestException("Stock quantity cannot be negative (current stock: " + prevStock + ").");
        }
        med.setStockQuantity(nextStock);
        Medicine saved = medicineRepository.save(med);
        if (prevStock != nextStock) {
            String note = (reason == null || reason.isBlank())
                    ? "Stock altered by pharmacist"
                    : "Stock altered by pharmacist: " + reason.trim();
            auditLogService.recordStockChange(
                    AuditAction.STOCK_UPDATED,
                    saved.getId(),
                    saved.getName(),
                    prevStock,
                    nextStock,
                    note
            );
        }
        return MedicineDtos.MedicineResponse.from(saved);
    }

    @Transactional
    public MedicineDtos.MedicineResponse uploadMedicineImage(Long pharmacyId, Long medId, MultipartFile image) {
        requireApprovedActivePharmacy(pharmacyId);
        assertMedicineOwnedByPharmacy(pharmacyId, medId);
        return medicineService.uploadImage(medId, image);
    }

    @Transactional
    public void softDeleteMedicine(Long pharmacyId, Long medId) {
        requireApprovedActivePharmacy(pharmacyId);
        assertMedicineOwnedByPharmacy(pharmacyId, medId);
        medicineService.softDelete(medId);
    }

    @Transactional(readOnly = true)
    public List<OrderDtos.OrderResponse> listOrders(Long pharmacyId) {
        requirePharmacy(pharmacyId);
        return orderRepository.findOrdersForPharmacy(pharmacyId)
                .stream().map(OrderDtos.OrderResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public OrderDtos.OrderResponse getOrderForPharmacy(Long pharmacyId, Long orderId) {
        requirePharmacy(pharmacyId);
        assertOrderBelongsToPharmacy(pharmacyId, orderId);
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        return OrderDtos.OrderResponse.from(order);
    }

    @Transactional
    public OrderDtos.OrderResponse updateOrderStatus(Long pharmacyId, Long orderId, OrderStatus status) {
        requireApprovedActivePharmacy(pharmacyId);
        assertOrderBelongsToPharmacy(pharmacyId, orderId);
        return orderService.updateStatus(orderId, status);
    }

    @Transactional
    public OrderDtos.OrderResponse reviewSubstitution(Long pharmacyId, Long orderId, OrderDtos.ReviewSubstitutionRequest req) {
        requireApprovedActivePharmacy(pharmacyId);
        assertOrderBelongsToPharmacy(pharmacyId, orderId);
        return orderService.reviewSubstitution(orderId, req);
    }

    @Transactional
    public OrderDtos.OrderResponse reviewInteraction(Long pharmacyId, Long orderId, OrderDtos.ReviewInteractionRequest req) {
        requireApprovedActivePharmacy(pharmacyId);
        assertOrderBelongsToPharmacy(pharmacyId, orderId);
        return orderService.reviewInteraction(orderId, req);
    }

    @Transactional(readOnly = true)
    public List<PrescriptionDtos.PrescriptionResponse> listPrescriptions(Long pharmacyId) {
        requirePharmacy(pharmacyId);
        return prescriptionRepository.findPrescriptionsForPharmacy(pharmacyId)
                .stream().map(PrescriptionDtos.PrescriptionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public Prescription getPrescriptionEntityForPharmacy(Long pharmacyId, Long prescriptionId) {
        requirePharmacy(pharmacyId);
        assertPrescriptionBelongsToPharmacy(pharmacyId, prescriptionId);
        return prescriptionRepository.findById(prescriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found"));
    }

    @Transactional
    public PrescriptionDtos.PrescriptionResponse reviewPrescription(
            Long pharmacyId, Long prescriptionId, PrescriptionDtos.ReviewPrescriptionRequest req) {
        requireApprovedActivePharmacy(pharmacyId);
        assertPrescriptionBelongsToPharmacy(pharmacyId, prescriptionId);
        return prescriptionService.review(prescriptionId, req);
    }

    // ---------- Guards ----------

    private Pharmacy requirePharmacy(Long pharmacyId) {
        if (pharmacyId == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This pharmacist account is not assigned to a pharmacy.");
        }
        return pharmacyRepository.findById(pharmacyId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Assigned pharmacy was not found."));
    }

    private Pharmacy requireApprovedActivePharmacy(Long pharmacyId) {
        Pharmacy pharmacy = requirePharmacy(pharmacyId);
        if (!pharmacy.isApproved() || !pharmacy.isActive()) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "Your pharmacy is pending admin approval or inactive. Changes are currently disabled."
            );
        }
        return pharmacy;
    }

    private void assertMedicineOwnedByPharmacy(Long pharmacyId, Long medId) {
        if (medicineRepository.findByIdAndPharmacyId(medId, pharmacyId).isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only manage medicines belonging to your own pharmacy.");
        }
    }

    private void assertOrderBelongsToPharmacy(Long pharmacyId, Long orderId) {
        if (!orderRepository.existsOrderForPharmacy(orderId, pharmacyId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only manage orders containing your pharmacy's medicines.");
        }
    }

    private void assertPrescriptionBelongsToPharmacy(Long pharmacyId, Long prescriptionId) {
        if (!prescriptionRepository.existsPrescriptionForPharmacy(prescriptionId, pharmacyId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only review prescriptions linked to your pharmacy's orders.");
        }
    }

    private String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val.trim();
    }
}
