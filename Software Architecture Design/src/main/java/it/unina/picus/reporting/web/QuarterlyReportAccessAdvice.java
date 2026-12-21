package it.unina.picus.reporting.web;

import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.RecipientQueryService;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Puts ${canAccessQuarterlyReports} in every page (US#117 AC1): true only for an Operatore
 * funded by the Banco, i.e. whose category requires an IBAN (INTERNO_BANCO or ESTERNO_BANCO).
 * An ESTERNO_OPT operator — paid by its OPT, with no IBAN — does not render the quarterly
 * report card/link. The category lives only in organizations (ADR-005), so reporting reads
 * it through organizations.api, like it already does for the Banco operator lists.
 * <p>
 * UI visibility only, for now: direct access to /schede/** stays governed by the role
 * check in the security configuration.
 */
@ControllerAdvice
class QuarterlyReportAccessAdvice {

    private final RecipientQueryService recipients;
    private final CurrentUserProvider currentUserProvider;

    QuarterlyReportAccessAdvice(RecipientQueryService recipients, CurrentUserProvider currentUserProvider) {
        this.recipients = recipients;
        this.currentUserProvider = currentUserProvider;
    }

    @ModelAttribute("canAccessQuarterlyReports")
    public boolean canAccessQuarterlyReports(Authentication authentication) {
        // Read from the login token, so pages that are not for Operatori never query the database.
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || !hasRole(authentication, Role.OPERATORE)) {
            return false;
        }
        try {
            return recipients.findByUserId(currentUserProvider.currentUserId())
                    .map(recipient -> recipient.operatorCategory() != null
                            && recipient.operatorCategory().requiresIban())
                    .orElse(false);
        } catch (IllegalStateException noAccount) {
            // Authenticated without a PICUS account (e.g. @WithMockUser): no category, no card.
            return false;
        }
    }

    private static boolean hasRole(Authentication authentication, Role role) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_" + role.name()));
    }
}
