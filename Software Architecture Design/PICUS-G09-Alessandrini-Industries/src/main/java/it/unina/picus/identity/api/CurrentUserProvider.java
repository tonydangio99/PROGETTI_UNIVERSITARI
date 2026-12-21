package it.unina.picus.identity.api;

import java.util.UUID;

/**
 * Who is making the current request (dettaglio identity, ADR-005).
 * There is no organization id: for OPT and Operatori currentUserId() is already the id of their Recipient.
 */
public interface CurrentUserProvider {
    UUID currentUserId();
    Role currentRole();
}
