package it.unina.picus.reporting.web;

import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.reporting.application.BancoReportingService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Popola il badge della card "Schede trimestrali" del Banco e il totale della
 * campanellina in navbar con le schede ricevute in attesa di valutazione,
 * analogamente a RequestBadgeAdvice per le richieste ricevute.
 */
@ControllerAdvice
public class BancoReportBadgeAdvice {

    private final ObjectProvider<BancoReportingService> reportingServiceProvider;
    private final ObjectProvider<CurrentUserProvider> currentUserProvider;

    public BancoReportBadgeAdvice(ObjectProvider<BancoReportingService> reportingServiceProvider,
                                  ObjectProvider<CurrentUserProvider> currentUserProvider) {
        this.reportingServiceProvider = reportingServiceProvider;
        this.currentUserProvider = currentUserProvider;
    }

    @ModelAttribute("pendingBancoReportsCount")
    public long populatePendingBancoReportsCount(Authentication authentication) {
        BancoReportingService reportingService = reportingServiceProvider.getIfAvailable();
        CurrentUserProvider currentUser = currentUserProvider.getIfAvailable();
        if (reportingService == null || currentUser == null || !isAuthenticated(authentication)) {
            return 0L;
        }
        try {
            if (currentUser.currentRole() == Role.BANCO) {
                return reportingService.countReportsAwaitingBancoReview();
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
