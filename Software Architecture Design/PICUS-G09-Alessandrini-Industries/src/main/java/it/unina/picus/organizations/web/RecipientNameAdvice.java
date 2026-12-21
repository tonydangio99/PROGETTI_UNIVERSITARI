package it.unina.picus.organizations.web;

import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Puts ${recipientName} (without operator qualifier) and ${activeRoleLabel} in every page.
 * The name lives only in organizations (ADR-005): identity cannot read it from here without a cycle,
 * so organizations, which already uses identity.api, adds it to the page. Null for the Banco.
 */
@ControllerAdvice
public class RecipientNameAdvice {

    private static final Pattern OPERATOR_QUALIFIER_PATTERN =
            Pattern.compile("^(.*?)\\s*\\((Operatore\\s+(?:Interno|Esterno))\\)\\s*$", Pattern.CASE_INSENSITIVE);

    private final RecipientQueryService recipients;
    private final CurrentUserProvider currentUserProvider;

    public RecipientNameAdvice(RecipientQueryService recipients, CurrentUserProvider currentUserProvider) {
        this.recipients = recipients;
        this.currentUserProvider = currentUserProvider;
    }

    @ModelAttribute("recipientName")
    public String recipientName(Authentication authentication) {
        return resolveRecipient(authentication)
                .map(RecipientDto::displayName)
                .map(RecipientNameAdvice::extractCleanName)
                .orElse(null);
    }

    @ModelAttribute("activeRoleLabel")
    public String activeRoleLabel(Authentication authentication) {
        if (!hasRole(authentication, Role.OPERATORE)) {
            return null;
        }
        return resolveRecipient(authentication)
                .map(RecipientNameAdvice::resolveOperatorRoleLabel)
                .orElse(null);
    }

    private Optional<RecipientDto> resolveRecipient(Authentication authentication) {
        // On the login page Spring passes an anonymous token, which counts as authenticated.
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        if (!hasRole(authentication, Role.OPT) && !hasRole(authentication, Role.OPERATORE)) {
            return Optional.empty();
        }
        try {
            return recipients.findByUserId(currentUserProvider.currentUserId());
        } catch (IllegalStateException noAccount) {
            // Authenticated without a PICUS account (e.g. @WithMockUser): the page works without a name.
            return Optional.empty();
        }
    }

    private static String extractCleanName(String rawName) {
        if (rawName == null) {
            return null;
        }
        Matcher matcher = OPERATOR_QUALIFIER_PATTERN.matcher(rawName);
        return matcher.matches() ? matcher.group(1).trim() : rawName.trim();
    }

    private static String resolveOperatorRoleLabel(RecipientDto recipient) {
        if (recipient == null) {
            return null;
        }
        if (recipient.operatorCategory() != null) {
            return recipient.operatorCategory().getLabel();
        }
        return extractOperatorRole(recipient.displayName());
    }

    private static String extractOperatorRole(String rawName) {
        if (rawName == null) {
            return null;
        }
        Matcher matcher = OPERATOR_QUALIFIER_PATTERN.matcher(rawName);
        if (!matcher.matches()) {
            return null;
        }
        String matched = matcher.group(2).trim();
        return matched.toLowerCase().contains("interno") ? "Operatore Interno" : "Operatore Esterno";
    }

    // Read from the login token, so pages that are not for OPT or Operatori never query the database.
    private static boolean hasRole(Authentication authentication, Role role) {
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_" + role.name()));
    }
}