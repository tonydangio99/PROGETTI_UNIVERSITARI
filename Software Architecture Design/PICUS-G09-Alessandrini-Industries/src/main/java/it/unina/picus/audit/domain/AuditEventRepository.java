package it.unina.picus.audit.domain;

import it.unina.picus.audit.api.AuditAction;
import it.unina.picus.audit.api.AuditEvent;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Registro append-only degli eventi di audit (ADR-029): si possono solo aggiungere e leggere eventi,
 * non esistono metodi per modificarli o cancellarli.
 */
public interface AuditEventRepository {

    void append(AuditEvent event);

    /** Eventi dell'utente con l'azione indicata a partire da {@code since} (incluso). */
    long countByActorAndActionSince(UUID actorId, AuditAction action, Instant since);

    /** Eventi dell'utente con l'azione indicata nell'intervallo [{@code from}, {@code to}]. */
    long countByActorAndActionBetween(UUID actorId, AuditAction action, Instant from, Instant to);

    boolean existsByActorAndActionSince(UUID actorId, AuditAction action, Instant since);

    /** Gli ultimi eventi con l'azione indicata, dal più recente. */
    List<AuditEvent> findLatestByAction(AuditAction action);

    /** Tutti gli eventi di un utente, dal più vecchio. */
    List<AuditEvent> findByActor(UUID actorId);
}
