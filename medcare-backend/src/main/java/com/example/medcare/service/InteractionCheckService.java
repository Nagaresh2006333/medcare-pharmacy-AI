package com.example.medcare.service;

import com.example.medcare.dto.InteractionDtos;
import com.example.medcare.entity.*;
import com.example.medcare.exception.BadRequestException;
import com.example.medcare.exception.ResourceNotFoundException;
import com.example.medcare.repository.CartItemRepository;
import com.example.medcare.repository.IngredientInteractionRepository;
import com.example.medcare.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Pure Java / database check against admin-verified ingredient-pair interactions.
 * Contains NO invented/hardcoded interaction data and NEVER tells users an unmatched order is safe.
 */
@Service
@RequiredArgsConstructor
public class InteractionCheckService {

    private static final List<OrderStatus> ACTIVE_ORDER_STATUSES =
            List.of(OrderStatus.PLACED, OrderStatus.CONFIRMED);

    private final IngredientInteractionRepository interactionRepository;
    private final CartItemRepository cartItemRepository;
    private final OrderRepository orderRepository;
    private final IngredientOverlapService ingredientOverlapService;

    @Transactional(readOnly = true)
    public List<InteractionDtos.InteractionResponse> listAllAdmin() {
        return interactionRepository.findAllByOrderByIdDesc()
                .stream()
                .map(InteractionDtos.InteractionResponse::from)
                .toList();
    }

    @Transactional
    public InteractionDtos.InteractionResponse create(InteractionDtos.InteractionRequest req) {
        String[] pair = canonicalPair(req.ingredientA(), req.ingredientB());
        interactionRepository
                .findByIngredientAIgnoreCaseAndIngredientBIgnoreCase(pair[0], pair[1])
                .ifPresent(existing -> {
                    throw new BadRequestException(
                            "An interaction entry for '" + pair[0] + " + " + pair[1] + "' already exists."
                    );
                });

        IngredientInteraction entity = IngredientInteraction.builder()
                .ingredientA(pair[0])
                .ingredientB(pair[1])
                .severity(req.severity())
                .warningText(req.warningText().trim())
                .source(req.source().trim())
                .active(req.active() == null || req.active())
                .build();

        return InteractionDtos.InteractionResponse.from(interactionRepository.save(entity));
    }

    @Transactional
    public InteractionDtos.InteractionResponse update(Long id, InteractionDtos.InteractionRequest req) {
        IngredientInteraction entity = interactionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Interaction entry not found: " + id));
        String[] pair = canonicalPair(req.ingredientA(), req.ingredientB());

        interactionRepository
                .findByIngredientAIgnoreCaseAndIngredientBIgnoreCase(pair[0], pair[1])
                .filter(other -> !other.getId().equals(id))
                .ifPresent(existing -> {
                    throw new BadRequestException(
                            "Another interaction entry for '" + pair[0] + " + " + pair[1] + "' already exists."
                    );
                });

        entity.setIngredientA(pair[0]);
        entity.setIngredientB(pair[1]);
        entity.setSeverity(req.severity());
        entity.setWarningText(req.warningText().trim());
        entity.setSource(req.source().trim());
        if (req.active() != null) {
            entity.setActive(req.active());
        }
        return InteractionDtos.InteractionResponse.from(interactionRepository.save(entity));
    }

    @Transactional
    public void delete(Long id) {
        IngredientInteraction entity = interactionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Interaction entry not found: " + id));
        interactionRepository.delete(entity);
    }

    @Transactional(readOnly = true)
    public InteractionDtos.InteractionCheckResponse checkCartAndActiveOrders(Long userId) {
        List<Medicine> cartMeds = cartItemRepository.findByUserIdOrderByIdAsc(userId)
                .stream()
                .map(cartItem -> cartItem.getMedicine())
                .toList();
        return checkMedicinesAndActiveOrders(userId, cartMeds);
    }

    @Transactional(readOnly = true)
    public InteractionDtos.InteractionCheckResponse checkMedicinesAndActiveOrders(
            Long userId,
            List<Medicine> currentMedicines) {

        List<IngredientInteraction> rules = interactionRepository.findByActiveTrueOrderBySeverityDescIdDesc();
        int totalRules = rules.size();

        if (currentMedicines == null || currentMedicines.isEmpty()) {
            return new InteractionDtos.InteractionCheckResponse(
                    false, false, totalRules, List.of(), buildNoMatchNotice(totalRules)
            );
        }

        // Collect normalized ingredient -> set of medicine names from current medicines + pending/confirmed orders
        Map<String, Set<String>> ingredientToMeds = new LinkedHashMap<>();
        addMedicines(ingredientToMeds, currentMedicines, null);

        List<Order> activeOrders = orderRepository.findByUserIdAndStatusInOrderByCreatedAtDesc(
                userId, ACTIVE_ORDER_STATUSES);
        for (Order order : activeOrders) {
            List<Medicine> orderMeds = order.getItems().stream()
                    .map(orderItem -> orderItem.getMedicine())
                    .toList();
            addMedicines(ingredientToMeds, orderMeds, "Order #" + order.getId());
        }

        List<InteractionDtos.InteractionMatch> matches = new ArrayList<>();
        for (IngredientInteraction rule : rules) {
            String keyA = normalize(rule.getIngredientA());
            String keyB = normalize(rule.getIngredientB());
            Set<String> medsA = ingredientToMeds.get(keyA);
            Set<String> medsB = ingredientToMeds.get(keyB);

            if (medsA != null && !medsA.isEmpty() && medsB != null && !medsB.isEmpty()) {
                Set<String> combined = new LinkedHashSet<>();
                combined.addAll(medsA);
                combined.addAll(medsB);
                matches.add(new InteractionDtos.InteractionMatch(
                        rule.getId(),
                        rule.getIngredientA(),
                        rule.getIngredientB(),
                        rule.getSeverity(),
                        rule.getSeverity().isSerious(),
                        rule.getWarningText(),
                        rule.getSource(),
                        List.copyOf(combined)
                ));
            }
        }

        boolean requiresPharmacist = matches.stream().anyMatch(match -> match.serious());
        String notice = matches.isEmpty()
                ? buildNoMatchNotice(totalRules)
                : requiresPharmacist
                        ? "Serious interaction match(es) found in the verified interaction table. "
                                + "This order will be held pending pharmacist review before confirmation."
                        : "Interaction match(es) found in the verified interaction table. "
                                + "Please review warnings and consult a licensed doctor or pharmacist.";

        return new InteractionDtos.InteractionCheckResponse(
                !matches.isEmpty(),
                requiresPharmacist,
                totalRules,
                matches,
                notice
        );
    }

    private void addMedicines(Map<String, Set<String>> map, List<Medicine> medicines, String sourceTag) {
        for (Medicine m : medicines) {
            if (m == null) {
                continue;
            }
            String label = sourceTag == null ? m.getName() : m.getName() + " (" + sourceTag + ")";
            for (String ingredient : ingredientOverlapService.parseIngredients(m)) {
                String key = normalize(ingredient);
                if (!key.isEmpty()) {
                    map.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(label);
                }
            }
        }
    }

    private String[] canonicalPair(String a, String b) {
        String cleanA = a == null ? "" : a.trim();
        String cleanB = b == null ? "" : b.trim();
        if (cleanA.isEmpty() || cleanB.isEmpty()) {
            throw new BadRequestException("Both ingredient names are required");
        }
        if (normalize(cleanA).equals(normalize(cleanB))) {
            throw new BadRequestException("Ingredient A and Ingredient B must be different");
        }
        if (normalize(cleanA).compareTo(normalize(cleanB)) <= 0) {
            return new String[] { cleanA, cleanB };
        }
        return new String[] { cleanB, cleanA };
    }

    private String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private String buildNoMatchNotice(int totalRules) {
        return "No matching entries were found in the verified interaction table ("
                + totalRules + " active rule(s) checked). "
                + "No match does NOT mean this combination is safe — always consult a licensed doctor or pharmacist.";
    }
}
