package it.unina.picus.requests.web;

import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.requests.application.RequestService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Popola nella navbar i badge delle code di richieste e incarichi (ADR-018),
 * analogamente a UnreadCountAdvice in communications.
 */
@ControllerAdvice
public class RequestBadgeAdvice {

    private final ObjectProvider<RequestService> requestServiceProvider;
    private final ObjectProvider<CurrentUserProvider> currentUserProvider;

    public RequestBadgeAdvice(ObjectProvider<RequestService> requestServiceProvider,
                              ObjectProvider<CurrentUserProvider> currentUserProvider) {
        this.requestServiceProvider = requestServiceProvider;
        this.currentUserProvider = currentUserProvider;
    }

    @ModelAttribute("updatedRequestsCount")
    public long populateUpdatedRequestsCount(Authentication authentication) {
        RequestService requestService = requestServiceProvider.getIfAvailable();
        CurrentUserProvider currentUser = currentUserProvider.getIfAvailable();
        if (requestService == null || currentUser == null || !isAuthenticated(authentication)) {
            return 0L;
        }
        try {
            if (currentUser.currentRole() == Role.OPT) {
                return requestService.countUnseenRequestsForCurrentOpt();
            }
        } catch (RuntimeException ignored) {
            return 0L;
        }
        return 0L;
    }

    @ModelAttribute("pendingAssignmentsCount")
    public long populatePendingAssignmentsCount(Authentication authentication) {
        RequestService requestService = requestServiceProvider.getIfAvailable();
        CurrentUserProvider currentUser = currentUserProvider.getIfAvailable();
        if (requestService == null || currentUser == null || !isAuthenticated(authentication)) {
            return 0L;
        }
        try {
            Role role = currentUser.currentRole();
            if (role == Role.OPT || role == Role.OPERATORE) {
                return requestService.countPendingAssignmentsForCurrentProvider();
            }
        } catch (RuntimeException ignored) {
            return 0L;
        }
        return 0L;
    }

    @ModelAttribute("pendingBancoRequestsCount")
    public long populatePendingBancoRequestsCount(Authentication authentication) {
        RequestService requestService = requestServiceProvider.getIfAvailable();
        CurrentUserProvider currentUser = currentUserProvider.getIfAvailable();
        if (requestService == null || currentUser == null || !isAuthenticated(authentication)) {
            return 0L;
        }
        try {
            if (currentUser.currentRole() == Role.BANCO) {
                return requestService.countPendingRequestsForBanco();
            }
        } catch (RuntimeException ignored) {
            return 0L;
        }
        return 0L;
    }

    private static boolean isAuthenticated(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
