package it.unina.picus.identity.application;

import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CurrentUserProviderImpl implements CurrentUserProvider {

    private final UserAccountRepository userAccountRepository;

    public CurrentUserProviderImpl(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UUID currentUserId() {
        return getAuthenticatedAccount().getId();
    }

    @Override
    @Transactional(readOnly = true)
    public Role currentRole() {
        return getAuthenticatedAccount().getRole();
    }

    private UserAccount getAuthenticatedAccount() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new IllegalStateException("Nessun utente autenticato nel contesto di sicurezza");
        }
        String email = authentication.getName().toLowerCase().trim();
        return userAccountRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Account utente non trovato: " + email));
    }
}
