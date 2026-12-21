package it.unina.picus.audit.infrastructure;

import it.unina.picus.audit.api.AuditAction;
import org.springframework.data.repository.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Repository append-only (ADR-029): estende {@link Repository} e non {@code JpaRepository}, così espone
 * solo salvataggio e letture, senza metodi di modifica o cancellazione.
 */
interface SpringDataAuditEventRepository extends Repository<AuditEventEntity, UUID> {

    AuditEventEntity save(AuditEventEntity entity);

    long countByActorIdAndActionAndOccurredAtGreaterThanEqual(UUID actorId, AuditAction action, Instant since);

    long countByActorIdAndActionAndOccurredAtBetween(UUID actorId, AuditAction action, Instant from, Instant to);

    boolean existsByActorIdAndActionAndOccurredAtGreaterThanEqual(UUID actorId, AuditAction action, Instant since);

    List<AuditEventEntity> findTop50ByActionOrderByOccurredAtDesc(AuditAction action);

    List<AuditEventEntity> findByActorIdOrderByOccurredAtAsc(UUID actorId);
}
