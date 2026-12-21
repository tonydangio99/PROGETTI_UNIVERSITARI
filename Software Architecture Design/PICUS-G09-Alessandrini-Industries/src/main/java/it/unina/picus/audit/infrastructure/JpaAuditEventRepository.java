package it.unina.picus.audit.infrastructure;

import it.unina.picus.audit.api.AuditAction;
import it.unina.picus.audit.api.AuditEvent;
import it.unina.picus.audit.domain.AuditEventRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
class JpaAuditEventRepository implements AuditEventRepository {

    @PersistenceContext
    private EntityManager entityManager;

    private final SpringDataAuditEventRepository events;

    JpaAuditEventRepository(SpringDataAuditEventRepository events) {
        this.events = events;
    }

    /** Sempre un INSERT (persist), mai un merge: un evento non viene mai riscritto. */
    @Override
    public void append(AuditEvent event) {
        entityManager.persist(new AuditEventEntity(event));
        entityManager.flush();
    }

    @Override
    public long countByActorAndActionSince(UUID actorId, AuditAction action, Instant since) {
        return events.countByActorIdAndActionAndOccurredAtGreaterThanEqual(actorId, action, since);
    }

    @Override
    public long countByActorAndActionBetween(UUID actorId, AuditAction action, Instant from, Instant to) {
        return events.countByActorIdAndActionAndOccurredAtBetween(actorId, action, from, to);
    }

    @Override
    public boolean existsByActorAndActionSince(UUID actorId, AuditAction action, Instant since) {
        return events.existsByActorIdAndActionAndOccurredAtGreaterThanEqual(actorId, action, since);
    }

    @Override
    public List<AuditEvent> findLatestByAction(AuditAction action) {
        return events.findTop50ByActionOrderByOccurredAtDesc(action).stream()
                .map(AuditEventEntity::toEvent)
                .toList();
    }

    @Override
    public List<AuditEvent> findByActor(UUID actorId) {
        return events.findByActorIdOrderByOccurredAtAsc(actorId).stream()
                .map(AuditEventEntity::toEvent)
                .toList();
    }
}
