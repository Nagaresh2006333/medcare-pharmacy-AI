package com.example.medcare.ai;

import com.example.medcare.dto.MedicineDtos;
import com.example.medcare.service.MedicineService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SubstituteFinderService {

    private final MedicineService medicineService;

    public MedicineDtos.SubstituteResponse findSubstitutes(Long medicineId) {
        return medicineService.findSubstitutes(medicineId);
    }
}
