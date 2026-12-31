package com.example.medcare.service;

import com.example.medcare.dto.OrderDtos;
import com.example.medcare.entity.CartItem;
import com.example.medcare.entity.Medicine;
import com.example.medcare.entity.Order;
import com.example.medcare.entity.OrderItem;
import com.example.medcare.entity.OrderStatus;
import com.example.medcare.repository.CartItemRepository;
import com.example.medcare.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java deterministic ingredient parsing and cross-order duplicate-ingredient checks.
 * No AI/LLM calls are used here.
 */
@Service
@RequiredArgsConstructor
public class IngredientOverlapService {

    private static final List<OrderStatus> ACTIVE_ORDER_STATUSES =
            List.of(OrderStatus.PLACED, OrderStatus.CONFIRMED);

    // Split multi-ingredient compositions on '+', ',', ';', '/', '&', or word 'and'
    private static final Pattern INGREDIENT_DELIMITER =
            Pattern.compile("\\s*(?:\\+|,|;|/|&|\\band\\b)\\s*", Pattern.CASE_INSENSITIVE);

    // Strip embedded strengths/units (e.g., 500mg, 60000 IU, 5%, 125 mg)
    private static final Pattern STRENGTH_UNIT_PATTERN =
            Pattern.compile("\\b\\d+(?:\\.\\d+)?\\s*(?:mg|mcg|ug|g|gm|ml|iu|%|w/w|w/v)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern TRAILING_FORM_CODE =
            Pattern.compile("\\s+(?:sr|xl|er|xr|dr|cr|ip|bp|usp)$", Pattern.CASE_INSENSITIVE);

    private static final Pattern STANDALONE_NUMBER = Pattern.compile("\\b\\d+(?:\\.\\d+)?\\b");

    private final CartItemRepository cartItemRepository;
    private final OrderRepository orderRepository;

    @Transactional(readOnly = true)
    public OrderDtos.IngredientOverlapResponse checkCartAgainstActiveOrders(Long userId) {
        List<CartItem> cartItems = cartItemRepository.findByUserIdOrderByIdAsc(userId);
        if (cartItems.isEmpty()) {
            return new OrderDtos.IngredientOverlapResponse(false, List.of());
        }

        List<Order> activeOrders = orderRepository.findByUserIdAndStatusInOrderByCreatedAtDesc(
                userId, ACTIVE_ORDER_STATUSES);

        return evaluateOverlaps(cartItems.stream()
                .map(cartItem -> cartItem.getMedicine())
                .toList(), activeOrders);
    }

    /**
     * Pure Java rule evaluator matching all individual ingredients of cart medicines against
     * medicines in pending (PLACED) and confirmed (CONFIRMED) orders.
     */
    public OrderDtos.IngredientOverlapResponse evaluateOverlaps(
            List<Medicine> cartMedicines,
            List<Order> existingOrders) {

        if (cartMedicines == null || cartMedicines.isEmpty() || existingOrders == null || existingOrders.isEmpty()) {
            return new OrderDtos.IngredientOverlapResponse(false, List.of());
        }

        // Map normalized ingredient -> list of cart medicine names containing it
        Map<String, String> displayNames = new LinkedHashMap<>();
        Map<String, Set<String>> cartIngredientToMeds = new LinkedHashMap<>();

        for (Medicine cartMed : cartMedicines) {
            if (cartMed == null) {
                continue;
            }
            for (String rawIngredient : parseIngredients(cartMed)) {
                String norm = normalizeKey(rawIngredient);
                if (norm.isEmpty()) {
                    continue;
                }
                displayNames.putIfAbsent(norm, toDisplayName(rawIngredient));
                cartIngredientToMeds.computeIfAbsent(norm, k -> new LinkedHashSet<>()).add(cartMed.getName());
            }
        }

        List<OrderDtos.IngredientOverlapWarning> warnings = new ArrayList<>();

        for (Order order : existingOrders) {
            if (order == null || !ACTIVE_ORDER_STATUSES.contains(order.getStatus())) {
                continue;
            }

            // Map normalized ingredient -> list of medicine names in THIS existing order
            Map<String, Set<String>> orderIngredientToMeds = new LinkedHashMap<>();
            for (OrderItem item : order.getItems()) {
                Medicine orderMed = item.getMedicine();
                if (orderMed == null) {
                    continue;
                }
                for (String rawIngredient : parseIngredients(orderMed)) {
                    String norm = normalizeKey(rawIngredient);
                    if (norm.isEmpty() || !cartIngredientToMeds.containsKey(norm)) {
                        continue;
                    }
                    displayNames.putIfAbsent(norm, toDisplayName(rawIngredient));
                    orderIngredientToMeds.computeIfAbsent(norm, k -> new LinkedHashSet<>()).add(orderMed.getName());
                }
            }

            for (var entry : orderIngredientToMeds.entrySet()) {
                String normIngredient = entry.getKey();
                String ingredientLabel = displayNames.getOrDefault(normIngredient, toDisplayName(normIngredient));
                List<String> cartMedNames = List.copyOf(cartIngredientToMeds.get(normIngredient));
                List<String> existingMedNames = List.copyOf(entry.getValue());
                String statusLabel = order.getStatus() == OrderStatus.PLACED ? "pending" : "confirmed";

                String message = String.format(
                        "Shares ingredient '%s' between cart item(s) [%s] and your %s Order #%d [%s].",
                        ingredientLabel,
                        String.join(", ", cartMedNames),
                        statusLabel,
                        order.getId(),
                        String.join(", ", existingMedNames)
                );

                warnings.add(new OrderDtos.IngredientOverlapWarning(
                        ingredientLabel,
                        cartMedNames,
                        order.getId(),
                        order.getStatus(),
                        existingMedNames,
                        message
                ));
            }
        }

        return new OrderDtos.IngredientOverlapResponse(!warnings.isEmpty(), warnings);
    }

    /**
     * Extracts individual ingredient names from a medicine, supporting multi-ingredient entries.
     * Prefers the dedicated `ingredient` field and falls back to `activeSalt`.
     */
    public List<String> parseIngredients(Medicine medicine) {
        String source = (medicine.getIngredient() != null && !medicine.getIngredient().isBlank())
                ? medicine.getIngredient()
                : medicine.getActiveSalt();
        return parseIngredientsFromText(source);
    }

    public List<String> parseIngredientsFromText(String composition) {
        if (composition == null || composition.isBlank()) {
            return List.of();
        }
        String[] parts = INGREDIENT_DELIMITER.split(composition.trim());
        List<String> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        for (String part : parts) {
            String cleaned = STRENGTH_UNIT_PATTERN.matcher(part).replaceAll(" ");
            cleaned = STANDALONE_NUMBER.matcher(cleaned).replaceAll(" ");
            cleaned = cleaned.replaceAll("[()\\[\\]]", " ").replaceAll("\\s+", " ").trim();
            cleaned = TRAILING_FORM_CODE.matcher(cleaned).replaceAll("").trim();

            if (cleaned.length() >= 2) {
                String key = normalizeKey(cleaned);
                if (seen.add(key)) {
                    result.add(toDisplayName(cleaned));
                }
            }
        }
        return result;
    }

    /**
     * Derives a clean strength string from legacy `activeSalt` text (e.g., "500mg + 125mg").
     */
    public String extractStrengthFromText(String composition) {
        if (composition == null || composition.isBlank()) {
            return "";
        }
        Matcher m = STRENGTH_UNIT_PATTERN.matcher(composition);
        List<String> strengths = new ArrayList<>();
        while (m.find()) {
            strengths.add(m.group().replaceAll("\\s+", "").trim());
        }
        return String.join(" + ", strengths);
    }

    private String normalizeKey(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private String toDisplayName(String value) {
        String[] words = value.toLowerCase(Locale.ROOT).trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(w.charAt(0)));
            if (w.length() > 1) {
                sb.append(w.substring(1));
            }
        }
        return sb.toString();
    }
}
