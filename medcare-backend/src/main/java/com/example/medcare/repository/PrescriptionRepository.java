package com.example.medcare.repository;

import com.example.medcare.entity.Prescription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PrescriptionRepository extends JpaRepository<Prescription, Long> {
    List<Prescription> findByUserIdOrderByUploadedAtDesc(Long userId);
    List<Prescription> findAllByOrderByUploadedAtDesc();
    List<Prescription> findByReviewedFalseOrderByUploadedAtAsc();
    Optional<Prescription> findByIdAndUserId(Long id, Long userId);
    long countByUserId(Long userId);
    long countByReviewedFalse();

    @org.springframework.data.jpa.repository.Query("""
            SELECT DISTINCT o.prescription FROM Order o
            JOIN o.items oi
            WHERE o.prescription IS NOT NULL
              AND oi.medicine.pharmacy.id = :pharmacyId
            ORDER BY o.prescription.uploadedAt DESC
            """)
    List<Prescription> findPrescriptionsForPharmacy(@org.springframework.data.repository.query.Param("pharmacyId") Long pharmacyId);

    @org.springframework.data.jpa.repository.Query("""
            SELECT CASE WHEN COUNT(o) > 0 THEN true ELSE false END
            FROM Order o
            JOIN o.items oi
            WHERE o.prescription.id = :prescriptionId
              AND oi.medicine.pharmacy.id = :pharmacyId
            """)
    boolean existsPrescriptionForPharmacy(
            @org.springframework.data.repository.query.Param("prescriptionId") Long prescriptionId,
            @org.springframework.data.repository.query.Param("pharmacyId") Long pharmacyId);
}
