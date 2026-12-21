package it.unina.picus.communications.web;

import it.unina.picus.communications.application.CommunicationService;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Popola il contatore globale ${unreadCount} nella navbar per OPT e Operatori (US#25).
 */
@ControllerAdvice
public class UnreadCountAdvice {

    private final CommunicationService communicationService;
    private final CurrentUserProvider currentUserProvider;

    public UnreadCountAdvice(
            CommunicationService communicationService,
            CurrentUserProvider currentUserProvider) {
        this.communicationService = communicationService;
        this.currentUserProvider = currentUserProvider;
    }

    @ModelAttribute("unreadCount")
    public long populateUnreadCount(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return 0L;
        }
        try {
            Role role = currentUserProvider.currentRole();
            if (role == Role.OPT || role == Role.OPERATORE) {
                return communicationService.countUnreadForCurrentUser();
            }
        } catch (RuntimeException ignored) {
            return 0L;
        }
        return 0L;
    }
}
