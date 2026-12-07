package com.smarthome.smarthome_backend.service;

import com.smarthome.smarthome_backend.entity.PasswordResetToken;
import com.smarthome.smarthome_backend.repository.PasswordResetTokenRepository;
import com.smarthome.smarthome_backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class PasswordResetService {
    private static final Logger logger = LoggerFactory.getLogger(PasswordResetService.class);
    private static final int TOKEN_BYTES = 32;
    private static final int TOKEN_LIFETIME_MINUTES = 30;
    private static final int REQUEST_COOLDOWN_MINUTES = 1;

    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final JavaMailSender mailSender;
    private final PasswordEncoder passwordEncoder;
    private final String fromAddress;
    private final String frontendUrl;
    private final boolean logResetLink;
    private final SecureRandom secureRandom = new SecureRandom();

    public PasswordResetService(
            UserRepository users,
            PasswordResetTokenRepository tokens,
            JavaMailSender mailSender,
            PasswordEncoder passwordEncoder,
            @Value("${app.mail.from}") String fromAddress,
            @Value("${app.frontend.url}") String frontendUrl,
            @Value("${app.password-reset.log-link:false}") boolean logResetLink) {
        this.users = users;
        this.tokens = tokens;
        this.mailSender = mailSender;
        this.passwordEncoder = passwordEncoder;
        this.fromAddress = fromAddress;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
        this.logResetLink = logResetLink;
    }

    @Transactional
    public void requestReset(String email) {
        var user = users.findByEmailIgnoreCase(email.trim()).orElse(null);
        if (user == null) return;

        var now = LocalDateTime.now();
        var existing = tokens.findByUserId(user.getId()).orElse(null);
        if (existing != null && existing.getCreatedAt().isAfter(now.minusMinutes(REQUEST_COOLDOWN_MINUTES))) {
            return;
        }
        tokens.deleteByUserId(user.getId());
        tokens.flush();

        byte[] randomToken = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(randomToken);
        var rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomToken);
        var resetToken = new PasswordResetToken();
        resetToken.setUser(user);
        resetToken.setTokenHash(hashToken(rawToken));
        resetToken.setExpiresAt(now.plusMinutes(TOKEN_LIFETIME_MINUTES));
        tokens.save(resetToken);

        try {
            sendResetEmail(user.getEmail(), rawToken);
        } catch (RuntimeException exception) {
            logger.error("Unable to send password reset email", exception);
            if (logResetLink) {
                logger.warn("Local-only password reset link (development use only): {}", resetLink(rawToken));
            }
        }
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        var tokenHash = hashToken(rawToken);
        var resetToken = tokens.findByTokenHash(tokenHash)
                .filter(token -> token.getExpiresAt().isAfter(LocalDateTime.now()))
                .orElseThrow(() -> new InvalidPasswordResetTokenException());
        resetToken.getUser().setPassword(passwordEncoder.encode(newPassword));
        tokens.delete(resetToken);
    }

    private void sendResetEmail(String recipient, String rawToken) {
        var link = resetLink(rawToken);
        var message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(recipient);
        message.setSubject("Réinitialisation de votre mot de passe SMART HOME");
        message.setText("""
                Bonjour,

                Une demande de réinitialisation du mot de passe de votre compte SMART HOME a été reçue.
                Pour choisir un nouveau mot de passe, ouvrez le lien ci-dessous dans les 30 minutes :

                %s

                Si vous n'êtes pas à l'origine de cette demande, ignorez cet e-mail.
                """.formatted(link));
        mailSender.send(message);
    }

    private String resetLink(String rawToken) {
        return frontendUrl + "/reset-password?token=" + rawToken;
    }

    private String hashToken(String token) {
        try {
            var digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    public static class InvalidPasswordResetTokenException extends RuntimeException {
        public InvalidPasswordResetTokenException() {
            super("The password reset link is invalid or expired");
        }
    }
}
