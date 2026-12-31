package com.example.medcare.controller;

import com.example.medcare.dto.AuthDtos;
import com.example.medcare.dto.UserDtos;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.service.AuthService;
import com.example.medcare.service.PasswordResetService;
import com.example.medcare.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserService userService;
    private final PasswordResetService passwordResetService;

    @PostMapping("/register")
    public ResponseEntity<AuthDtos.AuthResponse> register(@Valid @RequestBody AuthDtos.RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    public AuthDtos.AuthResponse login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<AuthDtos.MessageResponse> forgotPassword(
            @Valid @RequestBody AuthDtos.ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {
        String message = passwordResetService.requestPasswordReset(request.email(), resolveClientIp(httpRequest));
        return ResponseEntity.ok(new AuthDtos.MessageResponse(message));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<AuthDtos.MessageResponse> resetPassword(
            @Valid @RequestBody AuthDtos.ResetPasswordRequest request,
            HttpServletRequest httpRequest) {
        String message = passwordResetService.resetPassword(
                request.token(), request.newPassword(), resolveClientIp(httpRequest));
        return ResponseEntity.ok(new AuthDtos.MessageResponse(message));
    }

    @GetMapping("/me")
    public ResponseEntity<UserDtos.UserResponse> me(@AuthenticationPrincipal CustomUserDetails user) {
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(userService.getById(user.getId()));
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
