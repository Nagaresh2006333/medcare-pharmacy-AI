package com.example.medcare.service;

import com.example.medcare.dto.PrescriptionDtos;
import com.example.medcare.entity.Order;
import com.example.medcare.entity.OrderStatus;
import com.example.medcare.entity.Prescription;
import com.example.medcare.entity.User;
import com.example.medcare.exception.ResourceNotFoundException;
import com.example.medcare.repository.OrderRepository;
import com.example.medcare.repository.PrescriptionRepository;
import com.example.medcare.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PrescriptionService {

    private final PrescriptionRepository prescriptionRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final FileStorageService fileStorageService;
    private final OrderService orderService;
    private final AuditLogService auditLogService;

    @Transactional
    public PrescriptionDtos.PrescriptionResponse upload(Long userId, MultipartFile file, String summary) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        FileStorageService.StoredFile stored = fileStorageService.storePrescription(file);

        Prescription prescription = Prescription.builder()
                .user(user)
                .originalFileName(stored.originalFileName())
                .storedFileName(stored.storedFileName())
                .contentType(stored.contentType())
                .aiExtractedSummary(summary)
                .reviewed(false)
                .approved(false)
                .build();

        return PrescriptionDtos.PrescriptionResponse.from(prescriptionRepository.save(prescription));
    }

    @Transactional
    public Prescription saveEntity(User user, FileStorageService.StoredFile stored, String aiSummary) {
        Prescription prescription = Prescription.builder()
                .user(user)
                .originalFileName(stored.originalFileName())
                .storedFileName(stored.storedFileName())
                .contentType(stored.contentType())
                .aiExtractedSummary(aiSummary)
                .reviewed(false)
                .approved(false)
                .build();
        return prescriptionRepository.save(prescription);
    }

    @Transactional(readOnly = true)
    public List<PrescriptionDtos.PrescriptionResponse> listMy(Long userId) {
        return prescriptionRepository.findByUserIdOrderByUploadedAtDesc(userId)
                .stream()
                .map(PrescriptionDtos.PrescriptionResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PrescriptionDtos.PrescriptionResponse getMyById(Long userId, Long id) {
        Prescription p = prescriptionRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found"));
        return PrescriptionDtos.PrescriptionResponse.from(p);
    }

    @Transactional(readOnly = true)
    public Prescription getAccessiblePrescriptionEntity(Long userId, boolean isAdmin, Long id) {
        return isAdmin
                ? prescriptionRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Prescription not found"))
                : prescriptionRepository.findByIdAndUserId(id, userId)
                        .orElseThrow(() -> new ResourceNotFoundException("Prescription not found"));
    }

    @Transactional(readOnly = true)
    public List<PrescriptionDtos.PrescriptionResponse> listAllAdmin() {
        return prescriptionRepository.findAllByOrderByUploadedAtDesc()
                .stream()
                .map(PrescriptionDtos.PrescriptionResponse::from)
                .toList();
    }

    @Transactional
    public PrescriptionDtos.PrescriptionResponse review(Long id, PrescriptionDtos.ReviewPrescriptionRequest req) {
        Prescription p = prescriptionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found"));
        String previousState = !p.isReviewed()
                ? "PENDING"
                : (p.isApproved() ? "APPROVED" : "REJECTED");
        String rxLabel = "Prescription #" + p.getId()
                + (p.getUser() != null && p.getUser().getEmail() != null ? " (" + p.getUser().getEmail() + ")" : "");
        p.setReviewed(true);
        p.setApproved(req.approved());
        p.setPharmacistNotes(req.pharmacistNotes());
        Prescription saved = prescriptionRepository.saveAndFlush(p);
        PrescriptionDtos.PrescriptionResponse response = PrescriptionDtos.PrescriptionResponse.from(saved);

        auditLogService.recordPrescriptionReview(
                saved.getId(),
                rxLabel,
                previousState,
                req.approved(),
                req.pharmacistNotes()
        );

        // Advance linked orders based on pharmacist review decision (row-locked to prevent double restock)
        List<Order> linkedOrders = orderRepository.findByPrescriptionId(saved.getId());
        for (Order ref : linkedOrders) {
            Order order = orderRepository.findByIdForUpdate(ref.getId()).orElse(ref);
            if (order.getStatus() == OrderStatus.PLACED) {
                if (req.approved()) {
                    boolean subReady = !order.isRequiresSubstitutionApproval()
                            || (order.isSubstitutionReviewed() && order.isSubstitutionApproved());
                    boolean interactionReady = !order.isRequiresInteractionReview()
                            || (order.isInteractionReviewed() && order.isInteractionApproved());
                    if (subReady && interactionReady) {
                        order.setStatus(OrderStatus.CONFIRMED);
                    }
                } else {
                    order.setStatus(OrderStatus.CANCELLED);
                    orderService.restoreStockOnce(order);
                    continue;
                }
                orderRepository.saveAndFlush(order);
            }
        }

        return response;
    }
}
