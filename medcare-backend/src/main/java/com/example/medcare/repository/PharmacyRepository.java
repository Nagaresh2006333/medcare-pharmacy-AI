package com.example.medcare.repository;

import com.example.medcare.entity.Pharmacy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PharmacyRepository extends JpaRepository<Pharmacy, Long> {
    boolean existsByLicenseNumberIgnoreCase(String licenseNumber);
    Optional<Pharmacy> findByLicenseNumberIgnoreCase(String licenseNumber);
    List<Pharmacy> findAllByOrderByIdDesc();
    List<Pharmacy> findByActiveTrueAndApprovedTrueOrderByNameAsc();
}
