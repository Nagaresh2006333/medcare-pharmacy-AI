package com.example.medcare.controller;

import com.example.medcare.ai.SubstituteFinderService;
import com.example.medcare.dto.MedicineDtos;
import com.example.medcare.service.MedicineService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/medicines")
@RequiredArgsConstructor
public class MedicineController {

    private final MedicineService medicineService;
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
            @Valid @RequestBody MedicineDtos.MedicineRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(medicineService.create(request));
    }

    @PutMapping("/{id}")
    public MedicineDtos.MedicineResponse update(
            @PathVariable Long id,
            @Valid @RequestBody MedicineDtos.MedicineRequest request) {
        return medicineService.update(id, request);
    }

    @PostMapping(value = "/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MedicineDtos.MedicineResponse uploadImage(
            @PathVariable Long id,
            @RequestParam("image") MultipartFile image) {
        return medicineService.uploadImage(id, image);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        medicineService.softDelete(id);
        return ResponseEntity.noContent().build();
    }
}
