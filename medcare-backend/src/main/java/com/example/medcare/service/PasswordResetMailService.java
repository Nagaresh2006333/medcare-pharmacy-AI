package com.example.medcare.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Sends password reset links using SMTP settings sourced from environment variables.
 * Never logs raw reset tokens or throws details that could reveal account existence.
 */
@Slf4j
@Service
public class PasswordResetMailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailHost;
    private final String fromAddress;
    private final long expirationMinutes;

    public PasswordResetMailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${medcare.mail.from:no-reply@medcare.local}") String fromAddress,
            @Value("${medcare.password-reset.expiration-minutes:15}") long expirationMinutes) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailHost = mailHost;
        this.fromAddress = fromAddress;
        this.expirationMinutes = expirationMinutes;
    }

    public boolean isMailConfigured() {
        return mailHost != null && !mailHost.isBlank() && mailSenderProvider.getIfAvailable() != null;
    }

    public void sendResetLink(String toEmail, String resetUrl) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailHost == null || mailHost.isBlank() || mailSender == null) {
            log.warn("Password reset email skipped: MAIL_HOST environment variable is not configured.");
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(toEmail);
        message.setSubject("Med-Care Pharmacy AI — Password Reset Request");
        message.setText("""
                Hello,

                We received a request to reset the password for your Med-Care Pharmacy AI account.

                Use the single-use link below to set a new password (this link expires in %d minutes):
                %s

                If you did not request a password reset, you can safely ignore this email. Your password will not change.

                — Med-Care Pharmacy AI
                """.formatted(expirationMinutes, resetUrl));

        try {
            mailSender.send(message);
        } catch (MailException ex) {
            // Log error server-side without revealing email or token to API clients
            log.error("Failed to send password reset email via configured SMTP host: {}", ex.getMessage());
        }
    }
}
