package it.unina.picus.audit.infrastructure;

import it.unina.picus.audit.api.AuditAction;
import it.unina.picus.audit.api.AuditEvent;
import it.unina.picus.audit.api.AuditOutcome;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/**
 * Riga append-only della tabella {@code audit_events} (ADR-029). L'entity è immutabile e non ha setter:
 * Hibernate non scrive mai UPDATE su questa tabella, e il repository applicativo non espone metodi
 * di aggiornamento o cancellazione. In produzione l'utente del database ha solo INSERT e SELECT.
 */
@Entity
@Immutable
@Table(
        name = "audit_events",
        indexes = @Index(name = "idx_audit_events_actor_action_occurred", columnList = "actor_id, action, occurred_at")
)
class AuditEventEntity {

    @Id
    private UUID id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "actor_id", nullable = false, updatable = false)
    private UUID actorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, updatable = false, length = 40)
    private AuditAction action;

    @Column(name = "resource_type", nullable = false, updatable = false, length = 64)
    private String resourceType;

    @Column(name = "resource_id", updatable = false)
    private UUID resourceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, updatable = false, length = 20)
    private AuditOutcome outcome;

    protected AuditEventEntity() {
    }

    AuditEventEntity(UUID id,
                     Instant occurredAt,
                     UUID actorId,
                     AuditAction action,
                     String resourceType,
                     UUID resourceId,
                     AuditOutcome outcome) {
        this.id = id;
        this.occurredAt = occurredAt;
        this.actorId = actorId;
        this.action = action;
        this.resourceType = resourceType;
        this.resourceId = resourceId;
        this.outcome = outcome;
    }

    AuditEventEntity(AuditEvent event) {
        this(event.id(), event.occurredAt(), event.actorId(), event.action(), event.resourceType(),
                event.resourceId(), event.outcome());
    }

    AuditEvent toEvent() {
        return new AuditEvent(id, occurredAt, actorId, action, resourceType, resourceId, outcome);
    }

    UUID getId() { return id; }
    Instant getOccurredAt() { return occurredAt; }
    UUID getActorId() { return actorId; }
    AuditAction getAction() { return action; }
    String getResourceType() { return resourceType; }
    UUID getResourceId() { return resourceId; }
    AuditOutcome getOutcome() { return outcome; }
}
