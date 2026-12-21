package it.unina.picus.identity.application;

import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.PasswordChangeService;
import it.unina.picus.identity.api.PasswordChangeValidationException;
import it.unina.picus.identity.domain.PasswordPolicy;
import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class PasswordChangeServiceImpl implements PasswordChangeService {

    private static final Logger log = LoggerFactory.getLogger(PasswordChangeServiceImpl.class);

    private final CurrentUserProvider currentUserProvider;
    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectProvider<SessionRegistry> sessionRegistryProvider;

    public PasswordChangeServiceImpl(CurrentUserProvider currentUserProvider,
                                     UserAccountRepository userAccountRepository,
                                     PasswordEncoder passwordEncoder,
                                     ObjectProvider<SessionRegistry> sessionRegistryProvider) {
        this.currentUserProvider = currentUserProvider;
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionRegistryProvider = sessionRegistryProvider;
    }

    @Override
    @Transactional
    public void changeOwnPassword(String currentPassword,
                                  String newPassword,
                                  String confirmPassword,
                                  String currentSessionId) {
        UUID userId = currentUserProvider.currentUserId();
        UserAccount account = userAccountRepository.findById(userId)
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new IllegalStateException("Account utente attivo non trovato: " + userId));

        List<PasswordChangeValidationException.FieldError> errors = new ArrayList<>();

        if (currentPassword == null || currentPassword.isEmpty()) {
            errors.add(new PasswordChangeValidationException.FieldError(
                    "currentPassword", "Inserisci la password attuale."));
        } else if (!passwordEncoder.matches(currentPassword, account.getPasswordHash())) {
            errors.add(new PasswordChangeValidationException.FieldError(
                    "currentPassword", "La password attuale non è corretta."));
        }

        for (PasswordPolicy.FieldError policyError : PasswordPolicy.validateNewPasswordByField(newPassword, confirmPassword)) {
            errors.add(new PasswordChangeValidationException.FieldError(
                    policyError.field(), policyError.message()));
        }

        if (newPassword != null && !newPassword.isEmpty()
                && passwordEncoder.matches(newPassword, account.getPasswordHash())) {
            errors.add(new PasswordChangeValidationException.FieldError(
                    "newPassword", "La nuova password deve essere diversa dalla password attuale."));
        }

        if (!errors.isEmpty()) {
            throw new PasswordChangeValidationException(errors);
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

        expireOtherActiveSessions(account.getEmail(), currentSessionId);
        log.info("AUDIT | event=PASSWORD_CHANGED | accountId={}", userId);
    }

    private void expireOtherActiveSessions(String email, String currentSessionId) {
        SessionRegistry registry = sessionRegistryProvider.getIfAvailable();
        if (registry == null) {
            return;
        }
        for (Object principal : registry.getAllPrincipals()) {
            if (principal instanceof UserDetails details
                    && details.getUsername().equalsIgnoreCase(email)) {
                for (SessionInformation session : registry.getAllSessions(principal, false)) {
                    if (currentSessionId == null || !currentSessionId.equals(session.getSessionId())) {
                        session.expireNow();
                    }
                }
            }
        }
    }
}
