package com.example.medcare.service;

import com.example.medcare.dto.DashboardDtos;
import com.example.medcare.dto.MedicineDtos;
import com.example.medcare.dto.OrderDtos;
import com.example.medcare.entity.OrderStatus;
import com.example.medcare.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final int LOW_STOCK_THRESHOLD = 10;
    private static final int EXPIRY_ALERT_DAYS = 60;

    private final OrderRepository orderRepository;
    private final CartItemRepository cartItemRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final AddressRepository addressRepository;
    private final UserRepository userRepository;
    private final MedicineRepository medicineRepository;

    @Transactional(readOnly = true)
    public DashboardDtos.UserDashboardResponse getUserDashboard(Long userId) {
        long totalOrders = orderRepository.countByUserId(userId);
        long deliveredOrders = orderRepository.countByUserIdAndStatus(userId, OrderStatus.DELIVERED);
        long cancelledOrders = orderRepository.countByUserIdAndStatus(userId, OrderStatus.CANCELLED);
        long activeOrders = Math.max(0, totalOrders - deliveredOrders - cancelledOrders);
        long cartCount = cartItemRepository.findByUserIdOrderByIdAsc(userId)
                .stream()
                .mapToLong(ci -> ci.getQuantity())
                .sum();
        long rxCount = prescriptionRepository.countByUserId(userId);
        long addressCount = addressRepository.countByUserId(userId);
        BigDecimal totalSpent = orderRepository.sumUserSpendExcluding(userId, OrderStatus.CANCELLED);

        List<OrderDtos.OrderResponse> recent = orderRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .limit(5)
                .map(OrderDtos.OrderResponse::from)
                .toList();

        return new DashboardDtos.UserDashboardResponse(
                userId,
                totalOrders,
                activeOrders,
                deliveredOrders,
                cartCount,
                rxCount,
                addressCount,
                totalSpent != null ? totalSpent : BigDecimal.ZERO,
                recent
        );
    }

    @Transactional(readOnly = true)
    public DashboardDtos.AdminDashboardResponse getAdminDashboard() {
        LocalDate expiryCutoff = LocalDate.now().plusDays(EXPIRY_ALERT_DAYS);

        List<MedicineDtos.MedicineResponse> lowStock = medicineRepository
                .findByActiveTrueAndStockQuantityLessThanEqualOrderByStockQuantityAsc(LOW_STOCK_THRESHOLD)
                .stream()
                .map(MedicineDtos.MedicineResponse::from)
                .toList();

        List<MedicineDtos.MedicineResponse> expiring = medicineRepository
                .findByActiveTrueAndExpiryDateLessThanEqualOrderByExpiryDateAsc(expiryCutoff)
                .stream()
                .map(MedicineDtos.MedicineResponse::from)
                .toList();

        List<OrderDtos.OrderResponse> recentOrders = orderRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .limit(8)
                .map(OrderDtos.OrderResponse::from)
                .toList();

        BigDecimal revenue = orderRepository.sumTotalRevenueExcluding(OrderStatus.CANCELLED);

        return new DashboardDtos.AdminDashboardResponse(
                userRepository.count(),
                medicineRepository.countByActiveTrue(),
                orderRepository.count(),
                prescriptionRepository.countByReviewedFalse(),
                medicineRepository.countByActiveTrueAndStockQuantityLessThanEqual(LOW_STOCK_THRESHOLD),
                medicineRepository.countByActiveTrueAndExpiryDateLessThanEqual(expiryCutoff),
                revenue != null ? revenue : BigDecimal.ZERO,
                lowStock,
                expiring,
                recentOrders
        );
    }
}
