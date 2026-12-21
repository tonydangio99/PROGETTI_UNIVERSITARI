package it.unina.picus.requests.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Contratto di persistenza dell'aggregato ServiceRequest (ADR-003, ADR-016, ADR-017).
 */
public interface ServiceRequestRepository {

    void save(ServiceRequest request);

    Optional<ServiceRequest> findById(UUID id);

    Optional<ServiceRequest> findByIdAndRequesterId(UUID id, UUID requesterId);

    Optional<ServiceRequest> findByAssignmentIdAndProviderId(UUID assignmentId, UUID providerId);

    boolean existsById(UUID id);

    /** Verifica la sola esistenza dell'incarico per distinguere IDOR (WARN) da inesistente (INFO) (ADR-012, ADR-021). */
    boolean existsAssignmentById(UUID assignmentId);

    /** Elenco del Banco (US#35): tutte le richieste, dalla più recente. Il Banco non ha filtro di proprietà (ADR-021). */
    List<ServiceRequest> findAllOrderByCreatedAtDesc();

    List<ServiceRequest> findByRequesterIdOrderByCreatedAtDesc(UUID requesterId);

    List<ServiceRequest> findByProviderIdOrderByCreatedAtDesc(UUID providerId);

    /** Conteggio per badge della OPT richiedente: lastStatusChangeAt > requesterSeenAt (ADR-018). */
    long countUnseenByRequesterId(UUID requesterId);

    /**
     * Conteggio per badge del Banco (ADR-018): richieste IN_ATTESA senza incarico PROPOSTO o ACCETTATO,
     * cioè quelle che il Banco deve ancora rifiutare, annullare o proporre a un erogatore.
     */
    long countPendingWithoutActiveAssignment();

    /** Conteggio per badge dell'erogatore: incarichi in stato PROPOSTO (ADR-018). */
    long countAssignmentsByProviderIdAndStatus(UUID providerId, AssignmentStatus status);

    /** ADR-035: trova le richieste IN_ATTESA con almeno un incarico PROPOSTO proposto entro {@code cutoff}. */
    List<ServiceRequest> findWithExpiredProposedAssignments(Instant cutoff);
}
