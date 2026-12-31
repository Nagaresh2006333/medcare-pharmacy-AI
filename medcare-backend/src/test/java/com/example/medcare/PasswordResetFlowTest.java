package com.example.medcare;

import com.example.medcare.entity.PasswordResetToken;
import com.example.medcare.entity.Role;
import com.example.medcare.entity.User;
import com.example.medcare.repository.PasswordResetTokenRepository;
import com.example.medcare.repository.UserRepository;
import com.example.medcare.service.PasswordResetMailService;
import com.example.medcare.service.PasswordResetRateLimiter;
import com.example.medcare.service.PasswordResetService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PasswordResetFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordResetTokenRepository tokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private PasswordResetRateLimiter rateLimiter;

    @MockitoBean private PasswordResetMailService mailService;

    private User user;

    @BeforeEach
    void setUp() {
        rateLimiter.clearAll();
        user = userRepository.save(User.builder()
                .name("Reset Tester")
                .email("reset.user@test.local")
                .password(passwordEncoder.encode("OldPass@123"))
                .role(Role.ROLE_USER)
                .build());
    }

    @Test
    void forgotPassword_doesNotRevealWhetherEmailIsRegistered() throws Exception {
        String regResp = mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.0.1")
                        .content("{\"email\":\"reset.user@test.local\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(PasswordResetService.GENERIC_FORGOT_MESSAGE))
                .andReturn().getResponse().getContentAsString();

        String unregResp = mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.0.2")
                        .content("{\"email\":\"nobody.here@test.local\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(PasswordResetService.GENERIC_FORGOT_MESSAGE))
                .andReturn().getResponse().getContentAsString();

        // Identical response body for registered and unregistered emails
        assertThat(unregResp).isEqualTo(regResp);

        // Email sent ONLY for the registered account
        verify(mailService, times(1)).sendResetLink(eq("reset.user@test.local"), anyString());
        verify(mailService, never()).sendResetLink(eq("nobody.here@test.local"), anyString());
    }

    @Test
    void resetPassword_storesOnlyHash_expiresIn15Minutes_isSingleUse() throws Exception {
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.1.1")
                        .content("{\"email\":\"reset.user@test.local\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendResetLink(eq("reset.user@test.local"), urlCaptor.capture());
        String resetUrl = urlCaptor.getValue();
        String rawToken = extractToken(resetUrl);

        assertThat(rawToken).hasSizeGreaterThanOrEqualTo(40);

        List<PasswordResetToken> saved = tokenRepository.findAll();
        assertThat(saved).hasSize(1);
        PasswordResetToken stored = saved.getFirst();

        // DB stores SHA-256 hash ONLY — never the raw token
        assertThat(stored.getTokenHash()).isEqualTo(PasswordResetService.sha256Hex(rawToken));
        assertThat(stored.getTokenHash()).isNotEqualTo(rawToken);
        assertThat(stored.getTokenHash()).hasSize(64);
        assertThat(stored.isUsed()).isFalse();

        // Expires in ~15 minutes
        long minutesUntilExpiry = Duration.between(stored.getCreatedAt(), stored.getExpiresAt()).toMinutes();
        assertThat(minutesUntilExpiry).isEqualTo(15);

        // Valid reset succeeds
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.1.1")
                        .content("{\"token\":\"" + rawToken + "\",\"newPassword\":\"NewPass@456\"}"))
                .andExpect(status().isOk());

        // Old password fails, new password works
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"reset.user@test.local\",\"password\":\"OldPass@123\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"reset.user@test.local\",\"password\":\"NewPass@456\"}"))
                .andExpect(status().isOk());

        // Reusing the SAME token fails (single-use)
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.1.1")
                        .content("{\"token\":\"" + rawToken + "\",\"newPassword\":\"AnotherPass@789\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void resetPassword_expiredToken_isRejected() throws Exception {
        String rawToken = "expired-random-token-value-1234567890";
        tokenRepository.save(PasswordResetToken.builder()
                .user(user)
                .tokenHash(PasswordResetService.sha256Hex(rawToken))
                .createdAt(Instant.now().minus(Duration.ofMinutes(20)))
                .expiresAt(Instant.now().minus(Duration.ofMinutes(5)))
                .used(false)
                .build());

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.2.1")
                        .content("{\"token\":\"" + rawToken + "\",\"newPassword\":\"NewPass@456\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This password reset link is invalid or has expired."));
    }

    @Test
    void forgotPassword_newRequestInvalidatesPreviousUnusedToken() throws Exception {
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.3.1")
                        .content("{\"email\":\"reset.user@test.local\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.3.2")
                        .content("{\"email\":\"reset.user@test.local\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(mailService, times(2)).sendResetLink(eq("reset.user@test.local"), urlCaptor.capture());
        String firstToken = extractToken(urlCaptor.getAllValues().get(0));
        String secondToken = extractToken(urlCaptor.getAllValues().get(1));

        // First token is now invalidated
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.3.1")
                        .content("{\"token\":\"" + firstToken + "\",\"newPassword\":\"NewPass@456\"}"))
                .andExpect(status().isBadRequest());

        // Second token succeeds
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.3.2")
                        .content("{\"token\":\"" + secondToken + "\",\"newPassword\":\"NewPass@456\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void forgotPassword_rateLimitsRepeatedRequestsIdenticallyForRegisteredAndUnregistered() throws Exception {
        // Default email limit is 3 per 15 min window
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/auth/forgot-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("X-Forwarded-For", "10.0.4." + i)
                            .content("{\"email\":\"unknown.person@test.local\"}"))
                    .andExpect(status().isOk());
        }
        // 4th attempt for unregistered email -> 429 Too Many Requests
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.4.9")
                        .content("{\"email\":\"unknown.person@test.local\"}"))
                .andExpect(status().isTooManyRequests());

        // Same 3-request limit applies to registered email
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/auth/forgot-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("X-Forwarded-For", "10.0.5." + i)
                            .content("{\"email\":\"reset.user@test.local\"}"))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "10.0.5.9")
                        .content("{\"email\":\"reset.user@test.local\"}"))
                .andExpect(status().isTooManyRequests());
    }

    private String extractToken(String resetUrl) {
        String query = URI.create(resetUrl).getQuery();
        assertThat(query).startsWith("token=");
        return query.substring("token=".length());
    }
}
