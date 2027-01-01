package com.example.medcare.repository;

import com.example.medcare.entity.Order;
import com.example.medcare.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {
    List<Order> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<Order> findByUserIdAndStatusInOrderByCreatedAtDesc(Long userId, List<OrderStatus> statuses);
    List<Order> findAllByOrderByCreatedAtDesc();
    Optional<Order> findByIdAndUserId(Long id, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id AND o.user.id = :userId")
    Optional<Order> findByIdAndUserIdForUpdate(@Param("id") Long id, @Param("userId") Long userId);
    List<Order> findByPrescriptionId(Long prescriptionId);
    long countByUserId(Long userId);
    long countByUserIdAndStatus(Long userId, OrderStatus status);
    long countByStatus(OrderStatus status);

    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o WHERE o.status <> :excludedStatus")
    BigDecimal sumTotalRevenueExcluding(@Param("excludedStatus") OrderStatus excludedStatus);

    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o WHERE o.user.id = :userId AND o.status <> :excludedStatus")
    BigDecimal sumUserSpendExcluding(@Param("userId") Long userId, @Param("excludedStatus") OrderStatus excludedStatus);

    @Query("""
            SELECT oi.medicine.id, COALESCE(SUM(oi.quantity), 0)
            FROM OrderItem oi
            JOIN oi.order o
            WHERE o.status <> :cancelledStatus
              AND o.createdAt >= :since
            GROUP BY oi.medicine.id
            """)
    List<Object[]> sumUnitsSoldSinceExcludingStatus(
            @Param("since") java.time.Instant since,
            @Param("cancelledStatus") OrderStatus cancelledStatus);

    @Query("""
            SELECT DISTINCT o FROM Order o
            JOIN o.items oi
            WHERE oi.medicine.pharmacy.id = :pharmacyId
            ORDER BY o.createdAt DESC
            """)
    List<Order> findOrdersForPharmacy(@Param("pharmacyId") Long pharmacyId);

    @Query("""
            SELECT COUNT(DISTINCT o) FROM Order o
            JOIN o.items oi
            WHERE oi.medicine.pharmacy.id = :pharmacyId
            """)
    long countOrdersForPharmacy(@Param("pharmacyId") Long pharmacyId);

    @Query("""
            SELECT CASE WHEN COUNT(oi) > 0 THEN true ELSE false END
            FROM OrderItem oi
            WHERE oi.order.id = :orderId
              AND oi.medicine.pharmacy.id = :pharmacyId
            """)
    boolean existsOrderForPharmacy(@Param("orderId") Long orderId, @Param("pharmacyId") Long pharmacyId);
}
