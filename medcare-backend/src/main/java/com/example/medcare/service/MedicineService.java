package com.example.medcare.service;

import com.example.medcare.dto.MedicineDtos;
import com.example.medcare.entity.AuditAction;
import com.example.medcare.entity.Medicine;
import com.example.medcare.exception.BadRequestException;
import com.example.medcare.exception.ResourceNotFoundException;
import com.example.medcare.repository.MedicineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MedicineService {

    private final MedicineRepository medicineRepository;
    private final FileStorageService fileStorageService;
    private final IngredientOverlapService ingredientOverlapService;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public List<MedicineDtos.MedicineResponse> search(
            String query,
            String category,
            Boolean rxRequired,
            boolean inStockOnly) {
        return medicineRepository.searchActive(
                        blankToNull(query),
                        blankToNull(category),
                        rxRequired,
                        inStockOnly)
                .stream()
                .map(MedicineDtos.MedicineResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public MedicineDtos.MedicinePageResponse searchPaged(
            String query,
            String category,
            java.math.BigDecimal minPrice,
            java.math.BigDecimal maxPrice,
            Boolean rxRequired,
            boolean inStockOnly,
            int page,
            int size,
            String sortBy,
            String sortDir) {

        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BadRequestException("Minimum price cannot be greater than maximum price");
        }

        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));

        // Explicit allow-list for sortable entity fields
        String sortField = switch (sortBy == null ? "name" : sortBy) {
            case "price" -> "price";
            case "stockQuantity" -> "stockQuantity";
            case "expiryDate" -> "expiryDate";
            default -> "name";
        };
        org.springframework.data.domain.Sort sort = "desc".equalsIgnoreCase(sortDir)
                ? org.springframework.data.domain.Sort.by(sortField).descending()
                : org.springframework.data.domain.Sort.by(sortField).ascending();

        var pageable = org.springframework.data.domain.PageRequest.of(safePage, safeSize, sort);
        var result = medicineRepository.searchActivePaged(
                blankToNull(query),
                blankToNull(category),
                minPrice,
                maxPrice,
                rxRequired,
                inStockOnly,
                pageable
        );

        return new MedicineDtos.MedicinePageResponse(
                result.getContent().stream().map(MedicineDtos.MedicineResponse::from).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isFirst(),
                result.isLast()
        );
    }

    @Transactional(readOnly = true)
    public List<String> categories() {
        return medicineRepository.findDistinctActiveCategories();
    }

    @Transactional(readOnly = true)
    public List<MedicineDtos.MedicineResponse> listAllAdmin() {
        return medicineRepository.findAllByOrderByIdDesc()
                .stream()
                .map(MedicineDtos.MedicineResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public MedicineDtos.MedicineResponse getById(Long id) {
        Medicine medicine = medicineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found: " + id));
        return MedicineDtos.MedicineResponse.from(medicine);
    }

    /**
     * Strict database matching (no AI) for cheaper, in-stock, unexpired alternatives sharing
     * the exact same ingredient composition, strength, and dosage form.
     * Any substitution requires pharmacist approval.
     */
    @Transactional(readOnly = true)
    public MedicineDtos.SubstituteResponse findSubstitutes(Long id) {
        Medicine original = medicineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found: " + id));

        String ingredient = blankToNull(original.getIngredient()) != null
                ? original.getIngredient()
                : String.join(" + ", ingredientOverlapService.parseIngredientsFromText(original.getActiveSalt()));
        String strength = blankToNull(original.getStrength()) != null
                ? original.getStrength()
                : "Standard";

        List<MedicineDtos.MedicineResponse> substitutes = medicineRepository
                .findStrictCheaperSubstitutes(
                        original.getId(),
                        ingredient,
                        strength,
                        original.getDosageForm(),
                        original.getPrice(),
                        java.time.LocalDate.now()
                )
                .stream()
                .map(MedicineDtos.MedicineResponse::from)
                .toList();

        return new MedicineDtos.SubstituteResponse(
                MedicineDtos.MedicineResponse.from(original),
                original.getActiveSalt(),
                ingredient,
                strength,
                original.getDosageForm(),
                true,
                "Any substitution requires licensed pharmacist approval before dispatch.",
                substitutes
        );
    }

    @Transactional
    public MedicineDtos.MedicineResponse create(MedicineDtos.MedicineRequest req) {
        String[] resolved = resolveCompositionFields(req);
        Medicine medicine = Medicine.builder()
                .name(req.name().trim())
                .activeSalt(resolved[0])
                .ingredient(resolved[1])
                .strength(resolved[2])
                .manufacturer(req.manufacturer().trim())
                .category(req.category().trim())
                .dosageForm(req.dosageForm().trim())
                .description(req.description() != null ? req.description().trim() : null)
                .price(req.price())
                .stockQuantity(req.stockQuantity())
                .rxRequired(req.resolvePrescriptionRequired())
                .batchNumber(req.batchNumber().trim())
                .expiryDate(req.expiryDate())
                .imageUrl(blankToNull(req.imageUrl()))
                .active(req.active() == null || req.active())
                .build();
        Medicine saved = medicineRepository.save(medicine);
        auditLogService.recordStockChange(
                AuditAction.STOCK_INITIALIZED,
                saved.getId(),
                saved.getName(),
                0,
                saved.getStockQuantity(),
                "Initial stock set when medicine was added"
        );
        return MedicineDtos.MedicineResponse.from(saved);
    }

    @Transactional
    public MedicineDtos.MedicineResponse update(Long id, MedicineDtos.MedicineRequest req) {
        Medicine medicine = medicineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found: " + id));
        Integer previousStock = medicine.getStockQuantity();
        String[] resolved = resolveCompositionFields(req);
        medicine.setName(req.name().trim());
        medicine.setActiveSalt(resolved[0]);
        medicine.setIngredient(resolved[1]);
        medicine.setStrength(resolved[2]);
        medicine.setManufacturer(req.manufacturer().trim());
        medicine.setCategory(req.category().trim());
        medicine.setDosageForm(req.dosageForm().trim());
        medicine.setDescription(req.description() != null ? req.description().trim() : null);
        medicine.setPrice(req.price());
        medicine.setStockQuantity(req.stockQuantity());
        medicine.setRxRequired(req.resolvePrescriptionRequired());
        medicine.setBatchNumber(req.batchNumber().trim());
        medicine.setExpiryDate(req.expiryDate());
        if (req.imageUrl() != null) {
            medicine.setImageUrl(blankToNull(req.imageUrl()));
        }
        if (req.active() != null) {
            medicine.setActive(req.active());
        }
        Medicine saved = medicineRepository.save(medicine);
        if (!java.util.Objects.equals(previousStock, saved.getStockQuantity())) {
            auditLogService.recordStockChange(
                    AuditAction.STOCK_UPDATED,
                    saved.getId(),
                    saved.getName(),
                    previousStock,
                    saved.getStockQuantity(),
                    "Stock quantity updated"
            );
        }
        return MedicineDtos.MedicineResponse.from(saved);
    }

    /**
     * Resolves synchronized [activeSalt, ingredient, strength] fields so both legacy activeSalt
     * and the explicit ingredient + strength fields stay consistent.
     */
    private String[] resolveCompositionFields(MedicineDtos.MedicineRequest req) {
        String rawSalt = blankToNull(req.activeSalt());
        String rawIngredient = blankToNull(req.ingredient());
        String rawStrength = blankToNull(req.strength());

        if (rawSalt == null && rawIngredient == null) {
            throw new BadRequestException("Active ingredient is required");
        }

        String ingredient = rawIngredient != null
                ? rawIngredient
                : String.join(" + ", ingredientOverlapService.parseIngredientsFromText(rawSalt));
        if (ingredient.isBlank()) {
            ingredient = rawSalt;
        }

        String strength = rawStrength != null
                ? rawStrength
                : (rawSalt != null ? blankToNull(ingredientOverlapService.extractStrengthFromText(rawSalt)) : null);

        String activeSalt = rawSalt != null
                ? rawSalt
                : (strength != null ? ingredient + " " + strength : ingredient);

        return new String[] { activeSalt, ingredient, strength };
    }

    @Transactional
    public MedicineDtos.MedicineResponse uploadImage(Long id, MultipartFile file) {
        Medicine medicine = medicineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found: " + id));
        FileStorageService.StoredFile stored = fileStorageService.storeMedicineImage(file);
        medicine.setImageUrl("/uploads/" + stored.storedFileName());
        return MedicineDtos.MedicineResponse.from(medicineRepository.save(medicine));
    }

    @Transactional
    public void softDelete(Long id) {
        Medicine medicine = medicineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found: " + id));
        medicine.setActive(false);
        medicineRepository.save(medicine);
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
