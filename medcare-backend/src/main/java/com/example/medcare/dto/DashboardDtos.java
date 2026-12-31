package com.example.medcare.dto;

import java.math.BigDecimal;
import java.util.List;

public final class DashboardDtos {
    private DashboardDtos() {}

    public record UserDashboardResponse(
            Long userId,
            long totalOrders,
            long activeOrders,
            long deliveredOrders,
            long cartItemsCount,
            long uploadedPrescriptions,
            long savedAddresses,
            BigDecimal totalSpent,
            List<OrderDtos.OrderResponse> recentOrders
    ) {}

    public record AdminDashboardResponse(
            long totalUsers,
            long totalMedicines,
            long totalOrders,
            long pendingRxReviews,
            long lowStockCount,
            long expiringSoonCount,
            BigDecimal totalRevenue,
            List<MedicineDtos.MedicineResponse> lowStockAlerts,
            List<MedicineDtos.MedicineResponse> expiringSoonAlerts,
            List<OrderDtos.OrderResponse> recentOrders
    ) {}
}
