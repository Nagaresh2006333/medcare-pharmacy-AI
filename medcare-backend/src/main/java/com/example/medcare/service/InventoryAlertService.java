package com.example.medcare.service;

import com.example.medcare.dto.InventoryAlertDtos;
import com.example.medcare.entity.Medicine;
import com.example.medcare.entity.OrderStatus;
import com.example.medcare.repository.MedicineRepository;
import com.example.medcare.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Simple, deterministic inventory alert calculations (expired, soon-to-expire, low-stock)
 * using the last 30 days of non-cancelled orders to estimate days of stock left.
 */
@Service
@RequiredArgsConstructor
public class InventoryAlertService {

    public static final int LOOKBACK_DAYS = 30;
    public static final int DEFAULT_LOW_STOCK_THRESHOLD = 10;
    public static final int DEFAULT_EXPIRING_SOON_DAYS = 60;

    private final MedicineRepository medicineRepository;
    private final OrderRepository orderRepository;

    @Transactional(readOnly = true)
    public InventoryAlertDtos.InventoryAlertsResponse getAlerts(int lowStockThreshold, int expiringSoonDays) {
        int safeLowStock = Math.max(0, lowStockThreshold);
        int safeExpiringDays = Math.max(1, expiringSoonDays);

        LocalDate today = LocalDate.now();
        LocalDate expiryCutoff = today.plusDays(safeExpiringDays);
        Instant since = Instant.now().minus(Duration.ofDays(LOOKBACK_DAYS));

        Map<Long, Long> soldLast30Days = new HashMap<>();
        for (Object[] row : orderRepository.sumUnitsSoldSinceExcludingStatus(since, OrderStatus.CANCELLED)) {
            if (row[0] instanceof Long medId && row[1] instanceof Number qty) {
                soldLast30Days.put(medId, qty.longValue());
            }
        }

        List<Medicine> activeMedicines = medicineRepository.findByActiveTrueOrderByNameAsc();

        List<InventoryAlertDtos.StockHealthItem> expired = new ArrayList<>();
        List<InventoryAlertDtos.StockHealthItem> expiringSoon = new ArrayList<>();
        List<InventoryAlertDtos.StockHealthItem> lowStock = new ArrayList<>();

        for (Medicine m : activeMedicines) {
            long unitsSold = soldLast30Days.getOrDefault(m.getId(), 0L);
            InventoryAlertDtos.StockHealthItem item = buildItem(m, today, unitsSold);

            if (m.getExpiryDate().isBefore(today)) {
                expired.add(item);
            } else if (!m.getExpiryDate().isAfter(expiryCutoff)) {
                expiringSoon.add(item);
            }

            if (m.getStockQuantity() <= safeLowStock) {
                lowStock.add(item);
            }
        }

        expired.sort(Comparator.comparing((InventoryAlertDtos.StockHealthItem item) -> item.expiryDate()));
        expiringSoon.sort(Comparator.comparing((InventoryAlertDtos.StockHealthItem item) -> item.expiryDate()));
        lowStock.sort(Comparator.comparingInt((InventoryAlertDtos.StockHealthItem item) -> item.stockQuantity())
                .thenComparing((InventoryAlertDtos.StockHealthItem item) -> item.name()));

        return new InventoryAlertDtos.InventoryAlertsResponse(
                safeLowStock,
                safeExpiringDays,
                LOOKBACK_DAYS,
                expired,
                expiringSoon,
                lowStock
        );
    }

    private InventoryAlertDtos.StockHealthItem buildItem(Medicine m, LocalDate today, long unitsSoldLast30Days) {
        long daysUntilExpiry = ChronoUnit.DAYS.between(today, m.getExpiryDate());
        int stock = m.getStockQuantity();

        Double avgDailyUsage = null;
        Integer estimatedDaysLeft = null;
        String label;

        if (stock <= 0) {
            estimatedDaysLeft = 0;
            label = "0 days (out of stock)";
            if (unitsSoldLast30Days > 0) {
                avgDailyUsage = roundTwo(unitsSoldLast30Days / (double) LOOKBACK_DAYS);
            }
        } else if (unitsSoldLast30Days <= 0) {
            label = "not enough data";
        } else {
            double daily = unitsSoldLast30Days / (double) LOOKBACK_DAYS;
            avgDailyUsage = roundTwo(daily);
            estimatedDaysLeft = (int) Math.floor(stock / daily);
            label = estimatedDaysLeft + (estimatedDaysLeft == 1 ? " day" : " days");
        }

        return new InventoryAlertDtos.StockHealthItem(
                m.getId(),
                m.getName(),
                m.getIngredient() != null ? m.getIngredient() : m.getActiveSalt(),
                m.getStrength(),
                m.getDosageForm(),
                m.getCategory(),
                m.getBatchNumber(),
                m.getExpiryDate(),
                daysUntilExpiry,
                stock,
                unitsSoldLast30Days,
                avgDailyUsage,
                estimatedDaysLeft,
                label
        );
    }

    private double roundTwo(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
