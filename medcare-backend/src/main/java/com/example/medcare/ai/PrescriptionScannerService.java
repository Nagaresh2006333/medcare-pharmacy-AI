package com.example.medcare.ai;

import com.example.medcare.dto.MedicineDtos;
import com.example.medcare.dto.PrescriptionDtos;
import com.example.medcare.entity.Medicine;
import com.example.medcare.entity.Prescription;
import com.example.medcare.entity.User;
import com.example.medcare.exception.ResourceNotFoundException;
import com.example.medcare.repository.MedicineRepository;
import com.example.medcare.repository.UserRepository;
import com.example.medcare.service.FileStorageService;
import com.example.medcare.service.PrescriptionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.content.Media;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class PrescriptionScannerService {

    public static final String UNCLEAR_MARKER = "UNCLEAR";

    private static final Set<String> UNCLEAR_SYNONYMS = Set.of(
            "", "null", "none", "n/a", "na", "unknown", "?", "??", "illegible",
            "unreadable", "unclear", "not visible", "not specified", "missing"
    );

    private final FileStorageService fileStorageService;
    private final PrescriptionService prescriptionService;
    private final MedicineRepository medicineRepository;
    private final UserRepository userRepository;
    private final GeminiClientFactory geminiClientFactory;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private static final String EXTRACTION_PROMPT = """
            Read this uploaded prescription image or PDF very carefully.
            IMPORTANT: NEVER guess or invent any unreadable, blurry, missing, or ambiguous value.
            If a medicine name, strength, or quantity cannot be read with high confidence, output exactly "UNCLEAR".

            Respond with ONLY valid JSON (no markdown fences, no commentary) matching this exact schema:
            {
              "doctorName": "string or UNCLEAR",
              "medicines": [
                {
                  "name": "exact brand or generic name, or UNCLEAR",
                  "strength": "exact strength e.g. 500mg or 500mg + 125mg, or UNCLEAR",
                  "quantity": "exact quantity e.g. 10 tablets or 1 bottle, or UNCLEAR",
                  "frequency": "frequency if clearly visible, or UNCLEAR",
                  "rxRequired": true
                }
              ],
              "notes": "brief non-diagnostic note flagging any blurry/unclear handwriting for pharmacist review"
            }
            If the image is unreadable or not a prescription, return empty medicines array and explain in notes.
            """;

    public PrescriptionDtos.PrescriptionScanResponse scan(Long userId, MultipartFile file) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        FileStorageService.StoredFile stored = fileStorageService.storePrescription(file);
        List<Medicine> activeCatalog = medicineRepository.findByActiveTrueOrderByNameAsc();

        String mode = GeminiClientFactory.MODE_FALLBACK;
        String doctorName = UNCLEAR_MARKER;
        String notes = "Prescription photo stored securely in private storage. Enable GEMINI_API_KEY for automated vision reading, or wait for pharmacist verification.";
        List<PrescriptionDtos.ScannedMedicineItem> extracted = new ArrayList<>();

        if (geminiClientFactory.isConfigured()) {
            try {
                var mimeType = MimeTypeUtils.parseMimeType(stored.contentType());
                Media media = new Media(mimeType, new FileSystemResource(stored.absolutePath()));

                String raw = geminiClientFactory.getChatClient()
                        .map(client -> client.prompt()
                                .user(u -> u.text(EXTRACTION_PROMPT).media(media))
                                .call()
                                .content())
                        .orElse(null);

                if (raw != null && !raw.isBlank()) {
                    String cleaned = stripJsonFences(raw);
                    JsonNode root = jsonMapper.readTree(cleaned);
                    doctorName = normalizeExtractedValue(root.path("doctorName").asString(""));
                    notes = root.path("notes").asString("Review extracted medicines carefully with a licensed pharmacist.");

                    JsonNode medsNode = root.path("medicines");
                    if (medsNode.isArray()) {
                        for (JsonNode n : medsNode) {
                            extracted.add(parseScannedItem(n));
                        }
                    }
                    mode = GeminiClientFactory.MODE_LIVE;
                }
            } catch (Exception ex) {
                log.warn("Gemini prescription vision scan failed; falling back to local mode: {}", ex.getMessage());
                notes = "Saved prescription securely for manual pharmacist review (AI vision scan unavailable).";
            }
        }

        // In fallback mode, only hint names explicitly present in filename — NEVER guess strength or quantity
        if (extracted.isEmpty() && mode.equals(GeminiClientFactory.MODE_FALLBACK)) {
            List<Medicine> fileHints = matchByWordBoundary(
                    stored.originalFileName().replace('_', ' ').replace('-', ' '),
                    activeCatalog
            );
            for (Medicine m : fileHints) {
                extracted.add(new PrescriptionDtos.ScannedMedicineItem(
                        m.getName(),
                        UNCLEAR_MARKER,
                        UNCLEAR_MARKER,
                        UNCLEAR_MARKER,
                        UNCLEAR_MARKER,
                        m.isRxRequired(),
                        true
                ));
            }
        }

        // Never match UNCLEAR names against the catalog
        Map<Long, Medicine> matchedMap = new LinkedHashMap<>();
        for (PrescriptionDtos.ScannedMedicineItem item : extracted) {
            if (!isUnclear(item.name())) {
                for (Medicine match : matchByWordBoundary(item.name(), activeCatalog)) {
                    matchedMap.putIfAbsent(match.getId(), match);
                }
            }
        }

        boolean hasUnclearValues = isUnclear(doctorName)
                || extracted.isEmpty()
                || extracted.stream().anyMatch(item -> item.unclear());

        List<MedicineDtos.MedicineResponse> matchedCatalog = matchedMap.values().stream()
                .map(MedicineDtos.MedicineResponse::from)
                .toList();

        String summary = buildSummaryText(mode, doctorName, hasUnclearValues, extracted, matchedCatalog, notes);
        Prescription saved = prescriptionService.saveEntity(user, stored, summary);

        return new PrescriptionDtos.PrescriptionScanResponse(
                PrescriptionDtos.PrescriptionResponse.from(saved),
                mode,
                doctorName,
                hasUnclearValues,
                extracted,
                matchedCatalog,
                notes,
                PharmacyGuardrails.MEDICAL_DISCLAIMER
        );
    }

    /**
     * Parses a JSON medicine node and deterministically marks unclear/missing values as UNCLEAR
     * instead of guessing.
     */
    PrescriptionDtos.ScannedMedicineItem parseScannedItem(JsonNode node) {
        String name = normalizeExtractedValue(node.path("name").asString(""));
        String strengthRaw = node.hasNonNull("strength")
                ? node.path("strength").asString("")
                : node.path("dosage").asString("");
        String strength = normalizeExtractedValue(strengthRaw);
        String quantity = normalizeExtractedValue(node.path("quantity").asString(""));
        String frequency = normalizeExtractedValue(node.path("frequency").asString(""));
        boolean rxRequired = node.path("rxRequired").asBoolean(true);

        boolean unclear = isUnclear(name) || isUnclear(strength) || isUnclear(quantity);
        return new PrescriptionDtos.ScannedMedicineItem(
                name,
                strength,
                quantity,
                strength,
                frequency,
                rxRequired,
                unclear
        );
    }

    String normalizeExtractedValue(String raw) {
        if (raw == null) {
            return UNCLEAR_MARKER;
        }
        String trimmed = raw.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (UNCLEAR_SYNONYMS.contains(lower)
                || lower.contains("unclear")
                || lower.contains("illegible")
                || lower.contains("unreadable")
                || trimmed.contains("?")) {
            return UNCLEAR_MARKER;
        }
        return trimmed;
    }

    boolean isUnclear(String value) {
        return value == null || value.isBlank() || UNCLEAR_MARKER.equalsIgnoreCase(value.trim());
    }

    /**
     * Regex word-boundary matcher (\b...\b) to avoid false substring hits.
     */
    List<Medicine> matchByWordBoundary(String candidateText, List<Medicine> catalog) {
        if (candidateText == null || candidateText.isBlank()) {
            return List.of();
        }
        String normalizedCandidate = candidateText.toLowerCase();
        List<Medicine> matches = new ArrayList<>();

        for (Medicine med : catalog) {
            String fullName = med.getName().trim();
            if (containsWordBoundary(normalizedCandidate, fullName.toLowerCase())) {
                matches.add(med);
                continue;
            }
            String firstToken = fullName.split("\\s+")[0].toLowerCase();
            if (firstToken.length() >= 4 && containsWordBoundary(normalizedCandidate, firstToken)) {
                matches.add(med);
                continue;
            }
            String saltFirstToken = med.getActiveSalt().split("[\\s+]+")[0].toLowerCase();
            if (saltFirstToken.length() >= 5 && containsWordBoundary(normalizedCandidate, saltFirstToken)) {
                matches.add(med);
            }
        }
        return matches;
    }

    private boolean containsWordBoundary(String text, String term) {
        String regex = "\\b" + Pattern.quote(term) + "\\b";
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(text).find();
    }

    private String stripJsonFences(String raw) {
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                return trimmed.substring(firstNewline + 1, lastFence).trim();
            }
        }
        return trimmed;
    }

    private String buildSummaryText(
            String mode,
            String doctorName,
            boolean hasUnclearValues,
            List<PrescriptionDtos.ScannedMedicineItem> extracted,
            List<MedicineDtos.MedicineResponse> matched,
            String notes) {
        List<String> itemSummaries = extracted.stream()
                .map(i -> String.format("%s | Strength: %s | Qty: %s%s",
                        i.name(), i.strength(), i.quantity(), i.unclear() ? " [UNCLEAR]" : ""))
                .toList();
        return "Mode: " + mode
                + " | Doctor: " + doctorName
                + " | UnclearFields: " + (hasUnclearValues ? "YES" : "NO")
                + " | Extracted: " + itemSummaries
                + " | Catalog Matches: " + matched.stream().map(medicine -> medicine.name()).toList()
                + " | Notes: " + notes;
    }
}
