package com.example.medcare.dto;

import java.time.LocalDate;
import java.util.List;

public final class InventoryAlertDtos {
    private InventoryAlertDtos() {}

    public record StockHealthItem(
            Long id,
            String name,
            String ingredient,
            String strength,
            String dosageForm,
            String category,
            String batchNumber,
            LocalDate expiryDate,
            long daysUntilExpiry,
            int stockQuantity,
            long unitsSoldLast30Days,
            Double avgDailyUsage,
            Integer estimatedDaysLeft,
            String daysOfStockLeftLabel
    ) {}

    public record InventoryAlertsResponse(
            int lowStockThreshold,
            int expiringSoonDays,
            int lookbackDays,
            List<StockHealthItem> expired,
            List<StockHealthItem> expiringSoon,
            List<StockHealthItem> lowStock
    ) {}
}
