package it.unina.picus.audit.api;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Evento di audit privo di dati personali o contenuti della risorsa (ADR-029): solo identificativi,
 * azione, esito e momento. Se {@code id} o {@code occurredAt} sono {@code null} vengono generati.
 *
 * @param resourceId può essere {@code null} per gli eventi non legati a una singola risorsa,
 *                   come {@link AuditAction#SECURITY_ALERT_SENT}
 */
public record AuditEvent(
        UUID id,
        Instant occurredAt,
        UUID actorId,
        AuditAction action,
        String resourceType,
        UUID resourceId,
        AuditOutcome outcome) {

    public AuditEvent {
        id = id != null ? id : UUID.randomUUID();
        occurredAt = occurredAt != null ? occurredAt : Instant.now();
        Objects.requireNonNull(actorId, "actorId obbligatorio");
        Objects.requireNonNull(action, "action obbligatoria");
        Objects.requireNonNull(resourceType, "resourceType obbligatorio");
        Objects.requireNonNull(outcome, "outcome obbligatorio");
    }

    public static AuditEvent of(UUID actorId,
                                AuditAction action,
                                String resourceType,
                                UUID resourceId,
                                AuditOutcome outcome) {
        return new AuditEvent(UUID.randomUUID(), Instant.now(), actorId, action, resourceType, resourceId, outcome);
    }

    /**
     * Tentativo di accesso negato a una risorsa di un altro utente, registrato nello stesso punto
     * del WARN di ADR-012 (per esempio {@code "COMMUNICATION"}, {@code "ASSIGNMENT"}).
     */
    public static AuditEvent accessDenied(UUID actorId, String resourceType, UUID resourceId) {
        return of(actorId, AuditAction.ACCESS_DENIED, resourceType, resourceId, AuditOutcome.DENIED);
    }

    /** Avviso inviato per l'utente che ha superato la soglia dei tentativi (QS#28). */
    public static AuditEvent securityAlertSent(UUID actorId, Instant occurredAt) {
        return new AuditEvent(UUID.randomUUID(), occurredAt, actorId, AuditAction.SECURITY_ALERT_SENT,
                "SECURITY_ALERT", null, AuditOutcome.SUCCESS);
    }
}
