package com.example.medcare.controller;

import com.example.medcare.ai.SubstituteFinderService;
import com.example.medcare.dto.MedicineDtos;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.service.MedicineService;
import com.example.medcare.service.PharmacyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/medicines")
@RequiredArgsConstructor
public class MedicineController {

    private final MedicineService medicineService;
    private final PharmacyService pharmacyService;
    private final SubstituteFinderService substituteFinderService;

    @GetMapping
    public List<MedicineDtos.MedicineResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean rxRequired,
            @RequestParam(defaultValue = "false") boolean inStockOnly) {
        return medicineService.search(q, category, rxRequired, inStockOnly);
    }

    @GetMapping("/page")
    public MedicineDtos.MedicinePageResponse searchPaged(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) java.math.BigDecimal minPrice,
            @RequestParam(required = false) java.math.BigDecimal maxPrice,
            @RequestParam(required = false) Boolean rxRequired,
            @RequestParam(defaultValue = "false") boolean inStockOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "8") int size,
            @RequestParam(defaultValue = "name") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return medicineService.searchPaged(q, category, minPrice, maxPrice, rxRequired, inStockOnly, page, size, sortBy, sortDir);
    }

    @GetMapping("/categories")
    public List<String> categories() {
        return medicineService.categories();
    }

    @GetMapping("/{id}")
    public MedicineDtos.MedicineResponse getById(@PathVariable Long id) {
        return medicineService.getById(id);
    }

    @GetMapping("/{id}/substitutes")
    public MedicineDtos.SubstituteResponse substitutes(@PathVariable Long id) {
        return substituteFinderService.findSubstitutes(id);
    }

    @PostMapping
    public ResponseEntity<MedicineDtos.MedicineResponse> create(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody MedicineDtos.MedicineRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pharmacyService.createMedicine(user.getPharmacyId(), request));
    }

    @PutMapping("/{id}")
    public MedicineDtos.MedicineResponse update(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @Valid @RequestBody MedicineDtos.MedicineRequest request) {
        return pharmacyService.updateMedicine(user.getPharmacyId(), id, request);
    }

    @PatchMapping("/{id}/stock")
    public MedicineDtos.MedicineResponse adjustStock(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @RequestBody PharmacyController.StockAdjustmentRequest request) {
        return pharmacyService.adjustStock(
                user.getPharmacyId(), id, request.stockQuantity(), request.delta(), request.reason());
    }

    @PostMapping(value = "/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MedicineDtos.MedicineResponse uploadImage(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @RequestParam("image") MultipartFile image) {
        return pharmacyService.uploadMedicineImage(user.getPharmacyId(), id, image);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        pharmacyService.softDeleteMedicine(user.getPharmacyId(), id);
        return ResponseEntity.noContent().build();
    }
}
