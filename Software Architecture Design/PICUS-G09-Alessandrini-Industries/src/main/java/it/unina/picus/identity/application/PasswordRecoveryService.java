package it.unina.picus.identity.application;

import it.unina.picus.identity.api.PasswordResetRequestedEvent;
import it.unina.picus.identity.domain.PasswordPolicy;
import it.unina.picus.identity.domain.PasswordResetToken;
import it.unina.picus.identity.domain.PasswordResetTokenRepository;
import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class PasswordRecoveryService {

    private static final int TOKEN_BYTE_LENGTH = 32;

    private final UserAccountRepository userAccountRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectProvider<SessionRegistry> sessionRegistryProvider;
    private final SecureRandom secureRandom = new SecureRandom();

    public PasswordRecoveryService(UserAccountRepository userAccountRepository,
                                   PasswordResetTokenRepository tokenRepository,
                                   PasswordEncoder passwordEncoder,
                                   ApplicationEventPublisher eventPublisher,
                                   ObjectProvider<SessionRegistry> sessionRegistryProvider) {
        this.userAccountRepository = userAccountRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
        this.sessionRegistryProvider = sessionRegistryProvider;
    }

    /**
     * Avvia il recupero password in modo anti-enumerazione (ADR-023):
     * se l'email non corrisponde a un account attivo non fa nulla e non lancia eccezioni.
     */
    @Transactional
    public void requestReset(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        Optional<UserAccount> accountOpt = userAccountRepository.findByEmail(normalizedEmail)
                .filter(UserAccount::isActive);
        if (accountOpt.isEmpty()) {
            return;
        }

        UserAccount account = accountOpt.get();
        Instant now = Instant.now();
        tokenRepository.invalidateUnusedTokensForUser(account.getId(), now);

        String rawToken = generateRawToken();
        String tokenHash = sha256Hex(rawToken);
        PasswordResetToken resetToken = PasswordResetToken.issue(account.getId(), tokenHash, now);
        tokenRepository.save(resetToken);

        eventPublisher.publishEvent(new PasswordResetRequestedEvent(
                account.getId(),
                account.getEmail(),
                rawToken,
                resetToken.getExpiresAt()
        ));
    }

    @Transactional(readOnly = true)
    public boolean isTokenUsable(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return false;
        }
        Instant now = Instant.now();
        return tokenRepository.findByTokenHash(sha256Hex(rawToken.trim()))
                .filter(token -> token.isUsable(now))
                .flatMap(token -> userAccountRepository.findById(token.getUserId()))
                .filter(UserAccount::isActive)
                .isPresent();
    }

    @Transactional
    public void completeReset(String rawToken, String newPassword, String confirmPassword) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidResetTokenException("Il link di ripristino non è valido o è scaduto.");
        }

        Instant now = Instant.now();
        PasswordResetToken token = tokenRepository.findByTokenHash(sha256Hex(rawToken.trim()))
                .filter(t -> t.isUsable(now))
                .orElseThrow(() -> new InvalidResetTokenException(
                        "Il link di ripristino non è valido, è già stato utilizzato o è scaduto."));

        UserAccount account = userAccountRepository.findById(token.getUserId())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new InvalidResetTokenException(
                        "Il link di ripristino non è più valido."));

        List<String> policyErrors = PasswordPolicy.validateNewPassword(newPassword, confirmPassword);
        if (!policyErrors.isEmpty()) {
            throw new PasswordValidationException(policyErrors);
        }

        UserAccount updated = new UserAccount(
                account.getId(),
                account.getEmail(),
                passwordEncoder.encode(newPassword),
                account.getRole(),
                account.isActive(),
                0,
                null,
                false,
                null,
                account.getAvatarFileId()
        );
        userAccountRepository.save(updated);
        tokenRepository.save(token.markUsed(now));
        expireActiveSessions(account.getEmail());
    }

    private void expireActiveSessions(String email) {
        SessionRegistry registry = sessionRegistryProvider.getIfAvailable();
        if (registry == null) {
            return;
        }
        for (Object principal : registry.getAllPrincipals()) {
            if (principal instanceof UserDetails details
                    && details.getUsername().equalsIgnoreCase(email)) {
                for (SessionInformation session : registry.getAllSessions(principal, false)) {
                    session.expireNow();
                }
            }
        }
    }

    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 non disponibile", e);
        }
    }

    public static class InvalidResetTokenException extends RuntimeException {
        public InvalidResetTokenException(String message) {
            super(message);
        }
    }

    public static class PasswordValidationException extends RuntimeException {
        private final List<String> errors;

        public PasswordValidationException(List<String> errors) {
            super(String.join(" ", errors));
            this.errors = errors;
        }

        public List<String> getErrors() {
            return errors;
        }
    }
}
