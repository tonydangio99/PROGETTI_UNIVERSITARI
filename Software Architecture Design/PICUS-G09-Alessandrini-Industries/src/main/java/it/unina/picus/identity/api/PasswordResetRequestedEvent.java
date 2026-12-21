package it.unina.picus.identity.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Evento pubblicato al commit della richiesta di recupero password (ADR-023).
 * Il token in chiaro esiste solo in memoria per comporre il link di reset e non viene mai loggato.
 */
public record PasswordResetRequestedEvent(
        UUID userId,
        String email,
        String rawToken,
        Instant expiresAt
) {
}
