package com.example.medcare.ai;

import com.example.medcare.dto.MedicineDtos;
import com.example.medcare.entity.Medicine;
import com.example.medcare.repository.MedicineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class PharmacyAssistantService {

    private final MedicineRepository medicineRepository;
    private final GeminiClientFactory geminiClientFactory;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public SseEmitter streamChat(String sessionId, String userMessage) {
        SseEmitter emitter = new SseEmitter(120_000L);

        Executors.newVirtualThreadPerTaskExecutor().submit(() -> {
            try {
                String safeSessionId = (sessionId == null || sessionId.isBlank()) ? UUID.randomUUID().toString() : sessionId.trim();
                List<Medicine> matched = findRelevantMedicines(userMessage);
                List<MedicineDtos.MedicineResponse> productDtos = matched.stream()
                        .map(MedicineDtos.MedicineResponse::from)
                        .toList();

                String activeMode = geminiClientFactory.getMode();
                sendEvent(emitter, "meta", jsonMapper.writeValueAsString(Map.of(
                        "sessionId", safeSessionId,
                        "mode", activeMode,
                        "model", geminiClientFactory.getModelName()
                )));

                boolean streamedLive = false;
                if (geminiClientFactory.isConfigured()) {
                    try {
                        String inventoryContext = buildInventoryContext(matched);
                        Flux<String> flux = geminiClientFactory.getChatClient()
                                .orElseThrow()
                                .prompt()
                                .system(PharmacyGuardrails.ASSISTANT_SYSTEM_PROMPT + "\n\nLIVE DATABASE SNAPSHOT:\n" + inventoryContext)
                                .user(userMessage)
                                .advisors(SessionAdvisors.session(safeSessionId))
                                .stream()
                                .content();

                        for (String chunk : flux.toIterable()) {
                            if (chunk != null && !chunk.isEmpty()) {
                                sendEvent(emitter, "chunk", jsonMapper.writeValueAsString(Map.of("text", chunk)));
                            }
                        }
                        streamedLive = true;
                    } catch (Exception ex) {
                        log.warn("Gemini streaming failed; switching to local DB fallback: {}", ex.getMessage());
                        sendEvent(emitter, "meta", jsonMapper.writeValueAsString(Map.of(
                                "sessionId", safeSessionId,
                                "mode", GeminiClientFactory.MODE_FALLBACK,
                                "model", "local-db-fallback"
                        )));
                    }
                }

                if (!streamedLive) {
                    String fallbackReply = buildLocalFallbackReply(userMessage, matched);
                    streamWords(emitter, fallbackReply);
                }

                sendEvent(emitter, "products", jsonMapper.writeValueAsString(productDtos));
                sendEvent(emitter, "done", jsonMapper.writeValueAsString(Map.of("ok", true)));
                emitter.complete();
            } catch (Exception ex) {
                log.error("SSE streaming error", ex);
                emitter.completeWithError(ex);
            }
        });

        return emitter;
    }

    private List<Medicine> findRelevantMedicines(String message) {
        List<Medicine> all = medicineRepository.findByActiveTrueOrderByNameAsc();
        if (message == null || message.isBlank()) {
            return all.stream().limit(6).toList();
        }

        String lower = message.toLowerCase();
        Map<Long, Medicine> hits = new LinkedHashMap<>();

        // Direct name, salt, category, or symptom-keyword heuristic matching
        Map<String, String> symptomToCategory = Map.ofEntries(
                Map.entry("fever", "Pain & Fever"),
                Map.entry("headache", "Pain & Fever"),
                Map.entry("pain", "Pain & Fever"),
                Map.entry("acidity", "Digestive Care"),
                Map.entry("gas", "Digestive Care"),
                Map.entry("reflux", "Digestive Care"),
                Map.entry("allergy", "Allergy & Cold"),
                Map.entry("sneeze", "Allergy & Cold"),
                Map.entry("cold", "Allergy & Cold"),
                Map.entry("cough", "Cough"),
                Map.entry("vitamin", "Vitamins"),
                Map.entry("immunity", "Vitamins"),
                Map.entry("antibiotic", "Antibiotics"),
                Map.entry("cut", "First Aid"),
                Map.entry("burn", "First Aid"),
                Map.entry("diabetes", "Diabetes Care"),
                Map.entry("sugar", "Diabetes Care"),
                Map.entry("heart", "Cardiac Care"),
                Map.entry("cholesterol", "Cardiac Care")
        );

        Set<String> matchedCategories = new LinkedHashSet<>();
        symptomToCategory.forEach((kw, cat) -> {
            if (Pattern.compile("\\b" + Pattern.quote(kw) + "\\b", Pattern.CASE_INSENSITIVE).matcher(lower).find()) {
                matchedCategories.add(cat.toLowerCase());
            }
        });

        for (Medicine m : all) {
            String nameFirst = m.getName().split("\\s+")[0].toLowerCase();
            String saltFirst = m.getActiveSalt().split("[\\s+]+")[0].toLowerCase();
            boolean nameMatch = lower.contains(m.getName().toLowerCase())
                    || (nameFirst.length() >= 4 && Pattern.compile("\\b" + Pattern.quote(nameFirst) + "\\b").matcher(lower).find());
            boolean saltMatch = lower.contains(m.getActiveSalt().toLowerCase())
                    || (saltFirst.length() >= 5 && Pattern.compile("\\b" + Pattern.quote(saltFirst) + "\\b").matcher(lower).find());
            boolean catMatch = matchedCategories.contains(m.getCategory().toLowerCase())
                    || lower.contains(m.getCategory().toLowerCase());

            if (nameMatch || saltMatch || catMatch) {
                hits.putIfAbsent(m.getId(), m);
            }
        }

        // Pull same-salt substitutes automatically for any out-of-stock hit
        List<Medicine> extras = new ArrayList<>();
        for (Medicine hit : new ArrayList<>(hits.values())) {
            if (hit.getStockQuantity() <= 0) {
                extras.addAll(medicineRepository
                        .findByActiveTrueAndActiveSaltIgnoreCaseAndStockQuantityGreaterThanAndIdNotOrderByPriceAsc(
                                hit.getActiveSalt(), 0, hit.getId()));
            }
        }
        extras.forEach(e -> hits.putIfAbsent(e.getId(), e));

        if (hits.isEmpty()) {
            return all.stream().limit(4).toList();
        }
        return hits.values().stream().limit(8).toList();
    }

    private String buildInventoryContext(List<Medicine> meds) {
        StringBuilder sb = new StringBuilder();
        for (Medicine m : meds) {
            sb.append(String.format(
                    "- ID:%d | %s | Salt: %s | Category: %s | Price: ₹%s | Stock: %d | RxRequired: %s%n",
                    m.getId(), m.getName(), m.getActiveSalt(), m.getCategory(),
                    m.getPrice(), m.getStockQuantity(), m.isRxRequired() ? "YES" : "NO"
            ));
        }
        return sb.toString();
    }

    private String buildLocalFallbackReply(String userMessage, List<Medicine> matched) {
        StringBuilder sb = new StringBuilder();
        sb.append("I am currently running in **Local DB Fallback Mode** (`GEMINI_API_KEY` not configured), ")
                .append("so here is live inventory information directly from the Med-Care database:\n\n");

        if (matched.isEmpty()) {
            sb.append("No direct catalog matches were found for \"").append(userMessage).append("\". ")
                    .append("Try searching by brand name (e.g., `Dolo 650`, `Azee 500`, `Pan 40`) or active salt (e.g., `Paracetamol`, `Pantoprazole`).\n\n");
        } else {
            sb.append("Matching items in our live inventory:\n");
            for (Medicine m : matched) {
                String stockLabel = m.getStockQuantity() > 0
                        ? m.getStockQuantity() + " in stock"
                        : "OUT OF STOCK";
                String rxLabel = m.isRxRequired() ? "Rx Required" : "OTC";
                sb.append(String.format("- **%s** (%s) — ₹%s | %s | %s%n",
                        m.getName(), m.getActiveSalt(), m.getPrice(), stockLabel, rxLabel));
            }
            sb.append("\nYou can use the **Add to Cart** cards below or expand **Substitutes** for lower-cost same-salt alternatives.\n\n");
        }

        sb.append("> ").append(PharmacyGuardrails.MEDICAL_DISCLAIMER);
        return sb.toString();
    }

    private void streamWords(SseEmitter emitter, String text) throws IOException, InterruptedException {
        String[] tokens = text.split("(?<=\\s)");
        for (String token : tokens) {
            sendEvent(emitter, "chunk", jsonMapper.writeValueAsString(Map.of("text", token)));
            Thread.sleep(18);
        }
    }

    private void sendEvent(SseEmitter emitter, String eventName, String jsonData) throws IOException {
        emitter.send(SseEmitter.event().name(eventName).data(jsonData));
    }
}
