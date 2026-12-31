package com.example.medcare.service;

import com.example.medcare.entity.PasswordResetToken;
import com.example.medcare.entity.User;
import com.example.medcare.exception.ApiException;
import com.example.medcare.exception.BadRequestException;
import com.example.medcare.repository.PasswordResetTokenRepository;
import com.example.medcare.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

@Service
public class PasswordResetService {

    public static final String GENERIC_FORGOT_MESSAGE =
            "If an account with that email exists, a password reset link has been sent. The link expires in 15 minutes.";
    private static final String INVALID_OR_EXPIRED_MESSAGE =
            "This password reset link is invalid or has expired.";

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetMailService mailService;
    private final PasswordResetRateLimiter rateLimiter;
    private final SecureRandom secureRandom = new SecureRandom();

    private final String frontendBaseUrl;
    private final long expirationMinutes;

    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            PasswordResetMailService mailService,
            PasswordResetRateLimiter rateLimiter,
            @Value("${medcare.password-reset.base-url:http://localhost:5173}") String frontendBaseUrl,
            @Value("${medcare.password-reset.expiration-minutes:15}") long expirationMinutes) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
        this.rateLimiter = rateLimiter;
        this.frontendBaseUrl = frontendBaseUrl.endsWith("/")
                ? frontendBaseUrl.substring(0, frontendBaseUrl.length() - 1)
                : frontendBaseUrl;
        this.expirationMinutes = Math.max(1, expirationMinutes);
    }

    /**
     * Handles forgot-password requests without revealing whether an email is registered.
     * Stores only the SHA-256 hash of a random 256-bit single-use token expiring in 15 minutes.
     */
    @Transactional
    public String requestPasswordReset(String rawEmail, String clientIp) {
        String normalizedEmail = rawEmail.trim().toLowerCase();
        String emailHash = sha256Hex(normalizedEmail);

        // Apply rate limiting identically for registered and unregistered emails
        if (!rateLimiter.allowForgotRequest(clientIp, emailHash)) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many password reset requests. Please wait a few minutes before trying again."
            );
        }

        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (userOpt.isEmpty()) {
            // Perform equivalent token generation & hashing work without persisting or sending anything
            generateAndHashToken();
            return GENERIC_FORGOT_MESSAGE;
        }

        User user = userOpt.get();
        Long userId = user.getId();
        String userEmail = user.getEmail();
        Instant now = Instant.now();

        // Invalidate any previously issued unused tokens for this user (clears L1 cache)
        tokenRepository.invalidateUnusedTokensForUser(userId, now);
        User managedUser = userRepository.getReferenceById(userId);

        String[] rawAndHash = generateAndHashToken();
        String rawToken = rawAndHash[0];
        String tokenHash = rawAndHash[1];

        PasswordResetToken entity = PasswordResetToken.builder()
                .user(managedUser)
                .tokenHash(tokenHash)
                .expiresAt(now.plus(Duration.ofMinutes(expirationMinutes)))
                .used(false)
                .createdAt(now)
                .build();
        tokenRepository.save(entity);

        String resetUrl = frontendBaseUrl + "/reset-password?token=" + rawToken;
        mailService.sendResetLink(userEmail, resetUrl);

        return GENERIC_FORGOT_MESSAGE;
    }

    /**
     * Validates a single-use password reset token (by hash), enforces 15-minute expiration,
     * prevents concurrent replay with a pessimistic lock, and updates the user's password.
     */
    @Transactional
    public String resetPassword(String rawToken, String newPassword, String clientIp) {
        if (!rateLimiter.allowResetAttempt(clientIp)) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many password reset attempts. Please wait a few minutes before trying again."
            );
        }

        if (rawToken == null || rawToken.isBlank()) {
            throw new BadRequestException(INVALID_OR_EXPIRED_MESSAGE);
        }

        String tokenHash = sha256Hex(rawToken.trim());
        PasswordResetToken token = tokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new BadRequestException(INVALID_OR_EXPIRED_MESSAGE));

        Instant now = Instant.now();
        if (token.isUsed() || !token.getExpiresAt().isAfter(now)) {
            throw new BadRequestException(INVALID_OR_EXPIRED_MESSAGE);
        }

        // Consume this token atomically (single-use)
        token.setUsed(true);
        token.setUsedAt(now);
        tokenRepository.save(token);

        User user = token.getUser();
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        // Invalidate any remaining unused tokens for this user
        tokenRepository.invalidateUnusedTokensForUser(user.getId(), now);

        return "Your password has been reset successfully. You can now sign in with your new password.";
    }

    private String[] generateAndHashToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return new String[] { rawToken, sha256Hex(rawToken) };
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", e);
        }
    }
}
