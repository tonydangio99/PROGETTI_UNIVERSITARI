package it.unina.picus.identity.application;

import it.unina.picus.identity.api.AccountCreatedEvent;
import it.unina.picus.identity.api.AccountProvisioningService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.domain.PasswordResetTokenRepository;
import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Service
public class AccountProvisioningServiceImpl implements AccountProvisioningService {

    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String SPECIAL = "!@#$%&*-_?";
    private static final String ALL_CHARS = UPPER + LOWER + DIGITS + SPECIAL;
    private static final int TEMP_PASSWORD_LENGTH = 16;

    private final UserAccountRepository userAccountRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectProvider<SessionRegistry> sessionRegistryProvider;
    private final SecureRandom secureRandom = new SecureRandom();

    public AccountProvisioningServiceImpl(UserAccountRepository userAccountRepository,
                                          PasswordResetTokenRepository passwordResetTokenRepository,
                                          PasswordEncoder passwordEncoder,
                                          ApplicationEventPublisher eventPublisher,
                                          ObjectProvider<SessionRegistry> sessionRegistryProvider) {
        this.userAccountRepository = userAccountRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
        this.sessionRegistryProvider = sessionRegistryProvider;
    }

    @Override
    @Transactional
    public void createAccount(UUID id, String email, Role role) {
        Objects.requireNonNull(id, "L'id dell'account è obbligatorio");
        validateAssignableRole(role);
        String normalizedEmail = normalizeEmail(email);

        String temporaryPassword = generateTemporaryPassword();
        Instant expiresAt = Instant.now().plus(UserAccount.TEMPORARY_PASSWORD_TTL);

        UserAccount account = new UserAccount(
                id,
                normalizedEmail,
                passwordEncoder.encode(temporaryPassword),
                role,
                true,
                0,
                null,
                true,
                expiresAt
        );
        userAccountRepository.save(account);
        eventPublisher.publishEvent(new AccountCreatedEvent(id, normalizedEmail, role, temporaryPassword));
    }

    @Override
    @Transactional
    public void updateAccount(UUID id, String email, Role role) {
        Objects.requireNonNull(id, "L'id dell'account è obbligatorio");
        validateAssignableRole(role);
        String normalizedEmail = normalizeEmail(email);

        UserAccount existing = userAccountRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Account non trovato: " + id));

        boolean credentialsChanged = !existing.getEmail().equalsIgnoreCase(normalizedEmail)
                || existing.getRole() != role;

        UserAccount updated = new UserAccount(
                existing.getId(),
                normalizedEmail,
                existing.getPasswordHash(),
                role,
                existing.isActive(),
                existing.getFailedAttempts(),
                existing.getLockedUntil(),
                existing.isMustChangePassword(),
                existing.getTemporaryPasswordExpiresAt(),
                existing.getAvatarFileId()
        );
        userAccountRepository.save(updated);

        if (credentialsChanged) {
            expireUserSessions(existing.getEmail());
        }
    }

    @Override
    @Transactional
    public void updateOwnEmail(UUID id, String email) {
        Objects.requireNonNull(id, "L'id dell'account è obbligatorio");
        String normalizedEmail = normalizeEmail(email);

        UserAccount existing = userAccountRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Account non trovato: " + id));

        if (!existing.getEmail().equalsIgnoreCase(normalizedEmail)
                && userAccountRepository.existsByEmailAndIdNot(normalizedEmail, id)) {
            throw new IllegalArgumentException("Email già presente");
        }

        UserAccount updated = new UserAccount(
                existing.getId(),
                normalizedEmail,
                existing.getPasswordHash(),
                existing.getRole(),
                existing.isActive(),
                existing.getFailedAttempts(),
                existing.getLockedUntil(),
                existing.isMustChangePassword(),
                existing.getTemporaryPasswordExpiresAt(),
                existing.getAvatarFileId()
        );
        userAccountRepository.save(updated);

        Authentication currentAuth = SecurityContextHolder.getContext().getAuthentication();
        if (currentAuth != null && currentAuth.getName() != null
                && currentAuth.getName().equalsIgnoreCase(existing.getEmail())) {
            UserDetails refreshedPrincipal = User.withUsername(normalizedEmail)
                    .password(existing.getPasswordHash())
                    .authorities(currentAuth.getAuthorities())
                    .accountLocked(existing.isLocked(Instant.now()))
                    .disabled(!existing.isActive())
                    .build();
            UsernamePasswordAuthenticationToken refreshedAuth = new UsernamePasswordAuthenticationToken(
                    refreshedPrincipal,
                    null,
                    refreshedPrincipal.getAuthorities()
            );
            refreshedAuth.setDetails(currentAuth.getDetails());
            SecurityContextHolder.getContext().setAuthentication(refreshedAuth);
        }
    }

    @Override
    @Transactional
    public void deactivate(UUID id) {
        UserAccount existing = userAccountRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Account non trovato: " + id));
        userAccountRepository.save(new UserAccount(
                existing.getId(),
                existing.getEmail(),
                existing.getPasswordHash(),
                existing.getRole(),
                false,
                existing.getFailedAttempts(),
                existing.getLockedUntil(),
                existing.isMustChangePassword(),
                existing.getTemporaryPasswordExpiresAt(),
                existing.getAvatarFileId()
        ));
    }

    @Override
    @Transactional
    public void reactivate(UUID id) {
        UserAccount existing = userAccountRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Account non trovato: " + id));
        userAccountRepository.save(new UserAccount(
                existing.getId(),
                existing.getEmail(),
                existing.getPasswordHash(),
                existing.getRole(),
                true,
                0,
                null,
                existing.isMustChangePassword(),
                existing.getTemporaryPasswordExpiresAt(),
                existing.getAvatarFileId()
        ));
    }

    @Override
    @Transactional
    public void regenerateTemporaryPassword(UUID id) {
        UserAccount existing = userAccountRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Account non trovato: " + id));
        validateAssignableRole(existing.getRole());

        String temporaryPassword = generateTemporaryPassword();
        Instant expiresAt = Instant.now().plus(UserAccount.TEMPORARY_PASSWORD_TTL);

        userAccountRepository.save(new UserAccount(
                existing.getId(),
                existing.getEmail(),
                passwordEncoder.encode(temporaryPassword),
                existing.getRole(),
                existing.isActive(),
                0,
                null,
                true,
                expiresAt,
                existing.getAvatarFileId()
        ));
        eventPublisher.publishEvent(
                new AccountCreatedEvent(existing.getId(), existing.getEmail(), existing.getRole(), temporaryPassword));
    }

    @Override
    @Transactional
    public void deleteAccount(UUID id) {
        Objects.requireNonNull(id, "L'id dell'account è obbligatorio");
        UserAccount existing = userAccountRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Account non trovato: " + id));
        validateAssignableRole(existing.getRole());

        expireUserSessions(existing.getEmail());
        passwordResetTokenRepository.deleteByUserId(id);
        userAccountRepository.deleteById(id);
    }

    private void expireUserSessions(String email) {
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

    @Override
    @Transactional(readOnly = true)
    public boolean isEmailTaken(String email, UUID excludingId) {
        if (email == null || email.isBlank()) {
            return false;
        }
        String normalized = normalizeEmail(email);
        return (excludingId == null)
                ? userAccountRepository.existsByEmail(normalized)
                : userAccountRepository.existsByEmailAndIdNot(normalized, excludingId);
    }

    private static void validateAssignableRole(Role role) {
        if (role == null || role == Role.BANCO) {
            throw new IllegalArgumentException("Ruolo non assegnabile dall'interfaccia di gestione utenti");
        }
    }

    private static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("L'email è obbligatoria");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String generateTemporaryPassword() {
        char[] chars = new char[TEMP_PASSWORD_LENGTH];
        chars[0] = UPPER.charAt(secureRandom.nextInt(UPPER.length()));
        chars[1] = LOWER.charAt(secureRandom.nextInt(LOWER.length()));
        chars[2] = DIGITS.charAt(secureRandom.nextInt(DIGITS.length()));
        chars[3] = SPECIAL.charAt(secureRandom.nextInt(SPECIAL.length()));
        for (int i = 4; i < TEMP_PASSWORD_LENGTH; i++) {
            chars[i] = ALL_CHARS.charAt(secureRandom.nextInt(ALL_CHARS.length()));
        }
        for (int i = chars.length - 1; i > 0; i--) {
            int j = secureRandom.nextInt(i + 1);
            char tmp = chars[i];
            chars[i] = chars[j];
            chars[j] = tmp;
        }
        return new String(chars);
    }
}
