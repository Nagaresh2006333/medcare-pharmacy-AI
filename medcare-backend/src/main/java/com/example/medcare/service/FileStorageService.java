package com.example.medcare.service;

import com.example.medcare.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "png", "jpg", "jpeg", "webp", "gif", "pdf"
    );
    private static final Set<String> ALLOWED_IMAGE_EXTENSIONS = Set.of(
            "png", "jpg", "jpeg", "webp", "gif"
    );

    private final Path publicUploadRoot;
    private final Path privatePrescriptionRoot;

    public FileStorageService(
            @Value("${medcare.upload.dir:uploads}") String uploadDir,
            @Value("${medcare.prescription.dir:uploads-private/prescriptions}") String prescriptionDir) {
        this.publicUploadRoot = Path.of(uploadDir).toAbsolutePath().normalize();
        this.privatePrescriptionRoot = Path.of(prescriptionDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.publicUploadRoot);
            Files.createDirectories(this.privatePrescriptionRoot);
        } catch (IOException e) {
            throw new IllegalStateException("Could not initialize storage directories", e);
        }
    }

    /**
     * Stores prescription photos/PDFs in a private directory OUTSIDE the public /uploads/** handler,
     * with UUID filenames, path-traversal guards, extension allow-list, and magic-byte validation.
     */
    public StoredFile storePrescription(MultipartFile file) {
        return store(file, ALLOWED_EXTENSIONS, "rx", privatePrescriptionRoot, true);
    }

    public StoredFile storeMedicineImage(MultipartFile file) {
        return store(file, ALLOWED_IMAGE_EXTENSIONS, "med", publicUploadRoot, false);
    }

    private StoredFile store(
            MultipartFile file,
            Set<String> allowedExtensions,
            String prefix,
            Path targetRoot,
            boolean verifyMagicBytes) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded file is empty");
        }

        String originalName = sanitizeOriginalName(file.getOriginalFilename());
        String extension = extractExtension(originalName);

        if (!allowedExtensions.contains(extension)) {
            throw new BadRequestException(
                    "Unsupported file type '." + extension + "'. Allowed: " + String.join(", ", allowedExtensions)
            );
        }

        String detectedMime = null;
        if (verifyMagicBytes) {
            detectedMime = detectAndVerifyMimeType(file, extension);
        }

        String storedName = prefix + "-" + UUID.randomUUID() + "." + extension;
        Path target = targetRoot.resolve(storedName).normalize();

        if (!target.startsWith(targetRoot)) {
            throw new BadRequestException("Invalid file path detected");
        }

        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to store uploaded file", e);
        }

        String contentType = detectedMime != null ? detectedMime : file.getContentType();
        if (contentType == null || contentType.isBlank()) {
            contentType = extension.equals("pdf") ? "application/pdf" : "image/" + extension;
        }

        return new StoredFile(originalName, storedName, contentType, target);
    }

    public Path resolveSafePrescriptionPath(String storedFileName) {
        String safeName = Path.of(storedFileName).getFileName().toString();
        Path resolved = this.privatePrescriptionRoot.resolve(safeName).normalize();
        if (!resolved.startsWith(this.privatePrescriptionRoot)) {
            throw new BadRequestException("Invalid prescription file reference");
        }
        // Backwards-compatibility fallback for any legacy files stored in public root before hardening
        if (!Files.exists(resolved)) {
            Path legacy = this.publicUploadRoot.resolve(safeName).normalize();
            if (legacy.startsWith(this.publicUploadRoot) && Files.exists(legacy)) {
                return legacy;
            }
        }
        return resolved;
    }

    public Path resolveSafePath(String storedFileName) {
        String safeName = Path.of(storedFileName).getFileName().toString();
        Path resolved = this.publicUploadRoot.resolve(safeName).normalize();
        if (!resolved.startsWith(this.publicUploadRoot)) {
            throw new BadRequestException("Invalid file reference");
        }
        return resolved;
    }

    private String detectAndVerifyMimeType(MultipartFile file, String extension) {
        byte[] header = new byte[12];
        int read;
        try (InputStream in = file.getInputStream()) {
            read = in.read(header);
        } catch (IOException e) {
            throw new BadRequestException("Could not read uploaded file contents");
        }

        if (read < 4) {
            throw new BadRequestException("Uploaded file is invalid or corrupted");
        }

        // PNG: 89 50 4E 47
        if (read >= 4 && header[0] == (byte) 0x89 && header[1] == 0x50 && header[2] == 0x4E && header[3] == 0x47) {
            return "image/png";
        }
        // JPEG: FF D8 FF
        if (header[0] == (byte) 0xFF && header[1] == (byte) 0xD8 && header[2] == (byte) 0xFF) {
            return "image/jpeg";
        }
        // GIF: GIF8
        if (header[0] == 'G' && header[1] == 'I' && header[2] == 'F' && header[3] == '8') {
            return "image/gif";
        }
        // PDF: %PDF
        if (header[0] == '%' && header[1] == 'P' && header[2] == 'D' && header[3] == 'F') {
            return "application/pdf";
        }
        // WebP: RIFF....WEBP
        if (read >= 12
                && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P') {
            return "image/webp";
        }

        throw new BadRequestException(
                "File content does not match a supported image or PDF format (extension: ." + extension + ")"
        );
    }

    private String sanitizeOriginalName(String raw) {
        if (raw == null || raw.isBlank()) {
            return "upload.png";
        }
        String base = raw.replace("\\", "/");
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        base = base.replaceAll("[^a-zA-Z0-9._-]", "_");
        return base.length() > 180 ? base.substring(base.length() - 180) : base;
    }

    private String extractExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            throw new BadRequestException("File must have a valid extension");
        }
        return fileName.substring(dot + 1).toLowerCase();
    }

    public record StoredFile(
            String originalFileName,
            String storedFileName,
            String contentType,
            Path absolutePath
    ) {}
}
