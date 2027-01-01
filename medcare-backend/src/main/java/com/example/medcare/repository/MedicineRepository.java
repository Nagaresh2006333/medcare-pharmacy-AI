package com.example.medcare.repository;

import com.example.medcare.entity.Medicine;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MedicineRepository extends JpaRepository<Medicine, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Medicine m WHERE m.id = :id")
    Optional<Medicine> findByIdForUpdate(@Param("id") Long id);

    /**
     * Atomic conditional stock deduction at the database row level.
     * Returns 1 if deducted safely (stock >= qty and active), 0 otherwise.
     * Immune to Hibernate L1 cache staleness under concurrent transactions.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Medicine m
            SET m.stockQuantity = m.stockQuantity - :qty
            WHERE m.id = :id
              AND m.active = true
              AND m.stockQuantity >= :qty
            """)
    int deductStockAtomically(@Param("id") Long id, @Param("qty") int qty);

    /**
     * Atomic stock restoration at the database row level.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Medicine m
            SET m.stockQuantity = m.stockQuantity + :qty
            WHERE m.id = :id
            """)
    int addStockAtomically(@Param("id") Long id, @Param("qty") int qty);

    @Query("SELECT m.stockQuantity FROM Medicine m WHERE m.id = :id")
    Optional<Integer> findStockQuantityById(@Param("id") Long id);

    List<Medicine> findByActiveTrueOrderByNameAsc();

    List<Medicine> findAllByOrderByIdDesc();

    List<Medicine> findByActiveTrueAndActiveSaltIgnoreCaseAndStockQuantityGreaterThanAndIdNotOrderByPriceAsc(
            String activeSalt, Integer minStock, Long excludeId);

    /**
     * Strict database-matched cheaper, in-stock, unexpired substitutes sharing the exact
     * same ingredient composition, strength, and dosage form (no AI).
     */
    @Query("""
            SELECT m FROM Medicine m
            WHERE m.active = true
              AND m.id <> :excludeId
              AND LOWER(TRIM(m.ingredient)) = LOWER(TRIM(:ingredient))
              AND LOWER(TRIM(m.strength)) = LOWER(TRIM(:strength))
              AND LOWER(TRIM(m.dosageForm)) = LOWER(TRIM(:dosageForm))
              AND m.price < :maxPrice
              AND m.stockQuantity > 0
              AND m.expiryDate > :today
            ORDER BY m.price ASC
            """)
    List<Medicine> findStrictCheaperSubstitutes(
            @Param("excludeId") Long excludeId,
            @Param("ingredient") String ingredient,
            @Param("strength") String strength,
            @Param("dosageForm") String dosageForm,
            @Param("maxPrice") java.math.BigDecimal maxPrice,
            @Param("today") LocalDate today);

    List<Medicine> findByActiveTrueAndStockQuantityLessThanEqualOrderByStockQuantityAsc(Integer threshold);

    List<Medicine> findByActiveTrueAndExpiryDateLessThanEqualOrderByExpiryDateAsc(LocalDate date);

    @Query("""
            SELECT m FROM Medicine m
            WHERE m.active = true
              AND (
                :query IS NULL OR :query = '' OR
                LOWER(m.name) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(m.activeSalt) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(m.ingredient) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(m.category) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(m.manufacturer) LIKE LOWER(CONCAT('%', :query, '%'))
              )
              AND (:category IS NULL OR :category = '' OR LOWER(m.category) = LOWER(:category))
              AND (:minPrice IS NULL OR m.price >= :minPrice)
              AND (:maxPrice IS NULL OR m.price <= :maxPrice)
              AND (:rxRequired IS NULL OR m.rxRequired = :rxRequired)
              AND (:inStockOnly = false OR m.stockQuantity > 0)
            """)
    Page<Medicine> searchActivePaged(
            @Param("query") String query,
            @Param("category") String category,
            @Param("minPrice") java.math.BigDecimal minPrice,
            @Param("maxPrice") java.math.BigDecimal maxPrice,
            @Param("rxRequired") Boolean rxRequired,
            @Param("inStockOnly") boolean inStockOnly,
            Pageable pageable);

    @Query("""
            SELECT m FROM Medicine m
            WHERE m.active = true
              AND (
                :query IS NULL OR :query = '' OR
                LOWER(m.name) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(m.activeSalt) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(m.category) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(m.manufacturer) LIKE LOWER(CONCAT('%', :query, '%'))
              )
              AND (:category IS NULL OR :category = '' OR LOWER(m.category) = LOWER(:category))
              AND (:rxRequired IS NULL OR m.rxRequired = :rxRequired)
              AND (:inStockOnly = false OR m.stockQuantity > 0)
            ORDER BY m.name ASC
            """)
    List<Medicine> searchActive(
            @Param("query") String query,
            @Param("category") String category,
            @Param("rxRequired") Boolean rxRequired,
            @Param("inStockOnly") boolean inStockOnly);

    @Query("SELECT DISTINCT m.category FROM Medicine m WHERE m.active = true ORDER BY m.category ASC")
    List<String> findDistinctActiveCategories();

    long countByActiveTrue();

    long countByActiveTrueAndStockQuantityLessThanEqual(Integer threshold);

    long countByActiveTrueAndExpiryDateLessThanEqual(LocalDate date);

    long countByPharmacyId(Long pharmacyId);

    List<Medicine> findByPharmacyIdOrderByIdDesc(Long pharmacyId);

    List<Medicine> findByPharmacyIsNull();

    Optional<Medicine> findByIdAndPharmacyId(Long id, Long pharmacyId);

    List<Medicine> findByPharmacyIdAndActiveTrueAndStockQuantityLessThanEqualOrderByStockQuantityAsc(
            Long pharmacyId, Integer threshold);

    List<Medicine> findByPharmacyIdAndActiveTrueAndExpiryDateLessThanEqualOrderByExpiryDateAsc(
            Long pharmacyId, LocalDate date);

    long countByPharmacyIdAndActiveTrue(Long pharmacyId);

    long countByPharmacyIdAndActiveTrueAndStockQuantityLessThanEqual(Long pharmacyId, Integer threshold);

    long countByPharmacyIdAndActiveTrueAndExpiryDateLessThanEqual(Long pharmacyId, LocalDate date);
}
