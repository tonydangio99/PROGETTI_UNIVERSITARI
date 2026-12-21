package it.unina.picus.reporting.web;

import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.reporting.application.QuarterlyReportService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Popola il badge "aggiornamento/i" della card "Schede trimestrali" nella
 * dashboard dell'Operatore (e il totale della campanellina) quando una sua
 * scheda è stata rifiutata dal Banco e attende correzione e rinvio.
 */
@ControllerAdvice
public class RejectedReportsBadgeAdvice {

    private final ObjectProvider<QuarterlyReportService> reportServiceProvider;
    private final ObjectProvider<CurrentUserProvider> currentUserProvider;

    public RejectedReportsBadgeAdvice(ObjectProvider<QuarterlyReportService> reportServiceProvider,
                                      ObjectProvider<CurrentUserProvider> currentUserProvider) {
        this.reportServiceProvider = reportServiceProvider;
        this.currentUserProvider = currentUserProvider;
    }

    @ModelAttribute("rejectedReportsCount")
    public long populateRejectedReportsCount(Authentication authentication) {
        QuarterlyReportService reportService = reportServiceProvider.getIfAvailable();
        CurrentUserProvider currentUser = currentUserProvider.getIfAvailable();
        if (reportService == null || currentUser == null || !isAuthenticated(authentication)) {
            return 0L;
        }
        try {
            if (currentUser.currentRole() == Role.OPERATORE) {
                return reportService.countRejectedReportsForCurrentOperator();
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
