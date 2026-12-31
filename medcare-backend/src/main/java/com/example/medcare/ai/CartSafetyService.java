package com.example.medcare.ai;

import com.example.medcare.dto.AiDtos;
import com.example.medcare.entity.CartItem;
import com.example.medcare.entity.Medicine;
import com.example.medcare.repository.CartItemRepository;
import com.example.medcare.repository.MedicineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class CartSafetyService {

    private static final Pattern INGREDIENT_TOKEN = Pattern.compile("[a-zA-Z]+");
    private static final Set<String> STOP_WORDS = Set.of(
            "mg", "ml", "mcg", "iu", "gm", "g", "sr", "xl", "er", "acid", "chloride",
            "hydroxide", "sodium", "potassium", "hydrochloride", "calcium", "tablet", "syrup"
    );

    private static final Set<String> NSAID_SALTS = Set.of(
            "ibuprofen", "diclofenac", "naproxen", "aceclofenac", "mefenamic", "ketorolac", "piroxicam", "nimesulide"
    );
    private static final Set<String> ANTIBIOTIC_SALTS = Set.of(
            "azithromycin", "amoxicillin", "clavulanic", "cefixime", "ciprofloxacin",
            "levofloxacin", "doxycycline", "metronidazole", "clindamycin", "ofloxacin"
    );

    private final CartItemRepository cartItemRepository;
    private final MedicineRepository medicineRepository;
    private final GeminiClientFactory geminiClientFactory;

    @Transactional(readOnly = true)
    public AiDtos.SafetyCheckResponse checkSafety(Long userId, List<Long> medicineIds) {
        List<Medicine> medicines = resolveMedicines(userId, medicineIds);
        List<AiDtos.SafetyAlert> alerts = new ArrayList<>();

        if (medicines.size() >= 2) {
            detectDuplicateSalts(medicines, alerts);
            detectHighRiskClassCombinations(medicines, alerts);
        }

        boolean hasRx = medicines.stream().anyMatch(medicine -> medicine.isRxRequired());
        if (hasRx) {
            List<String> rxNames = medicines.stream()
                    .filter(medicine -> medicine.isRxRequired())
                    .map(medicine -> medicine.getName())
                    .distinct()
                    .toList();
            alerts.add(new AiDtos.SafetyAlert(
                    "INFO",
                    "RX_REQUIRED",
                    "Prescription Verification Required",
                    "Your order includes Rx-only medicine(s). A valid prescription must be attached and approved by a licensed Med-Care pharmacist before dispatch.",
                    rxNames
            ));
        }

        String mode = GeminiClientFactory.MODE_FALLBACK;
        String aiSummary = buildLocalSummary(alerts);

        if (!alerts.isEmpty() && geminiClientFactory.isConfigured()) {
            try {
                String prompt = "Cart medicines: " + medicines.stream()
                        .map(m -> m.getName() + " (" + m.getActiveSalt() + ")")
                        .toList()
                        + "\nDetected alerts: " + alerts.stream()
                        .map(a -> a.severity() + " - " + a.title() + ": " + a.message())
                        .toList();

                String reply = geminiClientFactory.getChatClient()
                        .map(client -> client.prompt()
                                .system(PharmacyGuardrails.SAFETY_SYSTEM_PROMPT)
                                .user(prompt)
                                .call()
                                .content())
                        .orElse(null);

                if (reply != null && !reply.isBlank()) {
                    aiSummary = reply.trim();
                    mode = GeminiClientFactory.MODE_LIVE;
                }
            } catch (Exception ex) {
                log.warn("Gemini safety enrichment failed; keeping deterministic summary: {}", ex.getMessage());
            }
        }

        boolean hasWarnings = alerts.stream().anyMatch(a ->
                a.severity().equals("HIGH") || a.severity().equals("MEDIUM"));

        return new AiDtos.SafetyCheckResponse(
                hasWarnings,
                mode,
                alerts,
                aiSummary,
                PharmacyGuardrails.MEDICAL_DISCLAIMER
        );
    }

    private List<Medicine> resolveMedicines(Long userId, List<Long> medicineIds) {
        if (medicineIds != null && !medicineIds.isEmpty()) {
            return medicineRepository.findAllById(medicineIds);
        }
        return cartItemRepository.findByUserIdOrderByIdAsc(userId)
                .stream()
                .map(cartItem -> cartItem.getMedicine())
                .toList();
    }

    private void detectDuplicateSalts(List<Medicine> medicines, List<AiDtos.SafetyAlert> alerts) {
        Map<String, List<String>> saltToMeds = new LinkedHashMap<>();
        for (Medicine m : medicines) {
            Set<String> salts = extractPrimaryIngredients(m.getActiveSalt());
            for (String salt : salts) {
                saltToMeds.computeIfAbsent(salt, k -> new ArrayList<>()).add(m.getName());
            }
        }

        for (var entry : saltToMeds.entrySet()) {
            List<String> distinctNames = entry.getValue().stream().distinct().toList();
            if (distinctNames.size() >= 2) {
                String saltName = capitalize(entry.getKey());
                alerts.add(new AiDtos.SafetyAlert(
                        "HIGH",
                        "DUPLICATE_SALT",
                        "Duplicate Active Ingredient: " + saltName,
                        "Multiple items in your cart contain " + saltName
                                + ". Taking duplicate products can cause accidental overdose. Confirm with a pharmacist before proceeding.",
                        distinctNames
                ));
            }
        }
    }

    private void detectHighRiskClassCombinations(List<Medicine> medicines, List<AiDtos.SafetyAlert> alerts) {
        List<String> aspirinMeds = new ArrayList<>();
        List<String> nsaidMeds = new ArrayList<>();
        List<String> antibioticMeds = new ArrayList<>();

        for (Medicine m : medicines) {
            Set<String> salts = extractPrimaryIngredients(m.getActiveSalt());
            if (salts.contains("aspirin")) {
                aspirinMeds.add(m.getName());
            }
            if (salts.stream().anyMatch(NSAID_SALTS::contains)) {
                nsaidMeds.add(m.getName());
            }
            if (salts.stream().anyMatch(ANTIBIOTIC_SALTS::contains)) {
                antibioticMeds.add(m.getName());
            }
        }

        if (!aspirinMeds.isEmpty() && !nsaidMeds.isEmpty()) {
            List<String> combined = new ArrayList<>(aspirinMeds);
            nsaidMeds.stream().filter(n -> !combined.contains(n)).forEach(combined::add);
            alerts.add(new AiDtos.SafetyAlert(
                    "HIGH",
                    "DRUG_INTERACTION",
                    "Aspirin + NSAID Combination",
                    "Combining Aspirin with an NSAID increases stomach bleeding risk and may reduce Aspirin's cardioprotective effect. Please consult your doctor or pharmacist.",
                    combined
            ));
        }

        List<String> distinctNsaids = nsaidMeds.stream().distinct().toList();
        if (distinctNsaids.size() >= 2) {
            alerts.add(new AiDtos.SafetyAlert(
                    "HIGH",
                    "DUAL_NSAID",
                    "Multiple NSAIDs Detected",
                    "Taking more than one NSAID together increases gastrointestinal and kidney risk.",
                    distinctNsaids
            ));
        }

        List<String> distinctAntibiotics = antibioticMeds.stream().distinct().toList();
        if (distinctAntibiotics.size() >= 2) {
            alerts.add(new AiDtos.SafetyAlert(
                    "MEDIUM",
                    "DUAL_ANTIBIOTIC",
                    "Multiple Antibiotics in Cart",
                    "Multiple antibiotics should only be taken together if explicitly prescribed by a doctor.",
                    distinctAntibiotics
            ));
        }
    }

    private Set<String> extractPrimaryIngredients(String activeSalt) {
        if (activeSalt == null || activeSalt.isBlank()) {
            return Set.of();
        }
        Set<String> result = new LinkedHashSet<>();
        Matcher matcher = INGREDIENT_TOKEN.matcher(activeSalt.toLowerCase());
        while (matcher.find()) {
            String token = matcher.group();
            if (token.length() >= 4 && !STOP_WORDS.contains(token)) {
                result.add(token);
            }
        }
        return result;
    }

    private String buildLocalSummary(List<AiDtos.SafetyAlert> alerts) {
        if (alerts.isEmpty()) {
            return "No duplicate active ingredients matched in the cart check. "
                    + "Absence of a match does NOT mean this combination is safe — please consult a licensed doctor or pharmacist.";
        }
        long highCount = alerts.stream().filter(a -> "HIGH".equals(a.severity())).count();
        if (highCount > 0) {
            return "Detected " + highCount + " high-priority medication overlap/interaction warning(s). "
                    + "Please review the items above and confirm with a licensed pharmacist before placing your order.";
        }
        return "Detected " + alerts.size() + " informational/caution notice(s) for pharmacist verification.";
    }

    private String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
