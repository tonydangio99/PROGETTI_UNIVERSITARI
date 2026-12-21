package it.unina.picus.identity.infrastructure;

import it.unina.picus.identity.domain.UserAccountRepository;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class LoginAttemptListener {

    private final UserAccountRepository userAccountRepository;

    public LoginAttemptListener(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @EventListener
    @Transactional
    public void onAuthenticationFailure(AuthenticationFailureBadCredentialsEvent event) {
        Object principal = event.getAuthentication().getPrincipal();
        if (principal instanceof String email) {
            userAccountRepository.findByEmail(email.toLowerCase().trim()).ifPresent(user -> {
                user.registerFailedAttempt(Instant.now());
                userAccountRepository.save(user);
            });
        }
    }

    @EventListener
    @Transactional
    public void onAuthenticationSuccess(AuthenticationSuccessEvent event) {
        String email = event.getAuthentication().getName().toLowerCase().trim();
        userAccountRepository.findByEmail(email).ifPresent(user -> {
            if (user.getFailedAttempts() > 0 || user.getLockedUntil() != null) {
                user.resetFailedAttempts();
                userAccountRepository.save(user);
            }
        });
    }
}
