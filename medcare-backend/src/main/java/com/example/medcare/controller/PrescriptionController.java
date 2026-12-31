package com.example.medcare.controller;

import com.example.medcare.ai.PrescriptionScannerService;
import com.example.medcare.dto.PrescriptionDtos;
import com.example.medcare.entity.Prescription;
import com.example.medcare.entity.Role;
import com.example.medcare.exception.ResourceNotFoundException;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.service.FileStorageService;
import com.example.medcare.service.PrescriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@RestController
@RequestMapping("/api/prescriptions")
@RequiredArgsConstructor
public class PrescriptionController {

    private final PrescriptionService prescriptionService;
    private final PrescriptionScannerService prescriptionScannerService;
    private final FileStorageService fileStorageService;

    @GetMapping
    public List<PrescriptionDtos.PrescriptionResponse> listMy(@AuthenticationPrincipal CustomUserDetails user) {
        return prescriptionService.listMy(user.getId());
    }

    @GetMapping("/{id}")
    public PrescriptionDtos.PrescriptionResponse getMy(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        return prescriptionService.getMyById(user.getId(), id);
    }

    /**
     * Authenticated-only endpoint serving private prescription files.
     * Accessible solely by the prescription owner or ROLE_ADMIN (pharmacist).
     */
    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> downloadFile(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        boolean isAdmin = user.getRole() == Role.ROLE_ADMIN;
        Prescription p = prescriptionService.getAccessiblePrescriptionEntity(user.getId(), isAdmin, id);
        Path filePath = fileStorageService.resolveSafePrescriptionPath(p.getStoredFileName());
        if (!Files.exists(filePath)) {
            throw new ResourceNotFoundException("Prescription file not found");
        }

        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(p.getContentType());
        } catch (Exception ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }

        ContentDisposition disposition = ContentDisposition.inline()
                .filename(p.getOriginalFileName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(new FileSystemResource(filePath));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<PrescriptionDtos.PrescriptionResponse> upload(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(prescriptionService.upload(user.getId(), file, "Uploaded securely for pharmacist verification"));
    }

    @PostMapping(value = "/scan", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PrescriptionDtos.PrescriptionScanResponse scan(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestParam("image") MultipartFile image) {
        return prescriptionScannerService.scan(user.getId(), image);
    }
}
