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
}
