package com.example.medcare.ai;

import com.example.medcare.dto.MedicineDtos;
import com.example.medcare.repository.MedicineRepository;
import com.example.medcare.service.MedicineService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class PharmacyTools {

    private final MedicineRepository medicineRepository;
    private final MedicineService medicineService;

    @Tool(description = "Search live Med-Care Pharmacy inventory by medicine name, active salt, category, or manufacturer.")
    public List<MedicineDtos.MedicineResponse> searchInventory(
            @ToolParam(description = "Keyword such as brand name, salt like Paracetamol, or category") String keyword) {
        String q = keyword == null ? "" : keyword.trim();
        return medicineRepository.searchActive(q, null, null, false)
                .stream()
                .limit(10)
                .map(MedicineDtos.MedicineResponse::from)
                .toList();
    }

    @Tool(description = "Database-matched cheaper, in-stock, unexpired substitutes sharing the exact same ingredient, strength, and dosage form. Any substitution requires pharmacist approval.")
    public List<MedicineDtos.MedicineResponse> findSameSaltSubstitutes(
            @ToolParam(description = "Medicine ID to find substitutes for") Long medicineId) {
        return medicineService.findSubstitutes(medicineId).substitutes();
    }
}
