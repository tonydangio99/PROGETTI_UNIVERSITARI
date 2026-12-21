package it.unina.picus.requests.application;

import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.RequestStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Riga dell'elenco delle richieste ricevute dal Banco (US#35, ADR-017).
 * Il Banco ha la vista complessiva (ADR-008): vede anche se la richiesta ha un incarico attivo.
 * {@code awaitingReassignment} è vero se un erogatore ha rifiutato o rinunciato e la richiesta
 * va inoltrata a un nuovo erogatore (US#93, ADR-032).
 * {@code outcome} è l'esito registrato dall'erogatore ({@code EROGATA} o {@code NON_EROGATA}) per una
 * richiesta completata (US#92, ADR-032), altrimenti {@code null}.
 * {@code requesterPhone} è il numero di telefono della OPT richiedente, se presente.
 */
public record BancoRequestSummaryView(
        UUID id,
        String measureName,
        UUID requesterId,
        String requesterName,
        String requesterCity,
        BeneficiaryType beneficiaryType,
        Integer householdSize,
        RequestStatus status,
        LocalDateTime createdAt,
        LocalDateTime lastStatusChangeAt,
        boolean hasActiveAssignment,
        boolean awaitingReassignment,
        AssignmentStatus outcome,
        String requesterPhone
) {
    public BancoRequestSummaryView(UUID id,
                                   String measureName,
                                   UUID requesterId,
                                   String requesterName,
                                   String requesterCity,
                                   BeneficiaryType beneficiaryType,
                                   Integer householdSize,
                                   RequestStatus status,
                                   LocalDateTime createdAt,
                                   LocalDateTime lastStatusChangeAt,
                                   boolean hasActiveAssignment,
                                   boolean awaitingReassignment) {
        this(id, measureName, requesterId, requesterName, requesterCity, beneficiaryType, householdSize,
                status, createdAt, lastStatusChangeAt, hasActiveAssignment, awaitingReassignment, null, null);
    }

    public BancoRequestSummaryView(UUID id,
                                   String measureName,
                                   UUID requesterId,
                                   String requesterName,
                                   String requesterCity,
                                   BeneficiaryType beneficiaryType,
                                   Integer householdSize,
                                   RequestStatus status,
                                   LocalDateTime createdAt,
                                   LocalDateTime lastStatusChangeAt,
                                   boolean hasActiveAssignment) {
        this(id, measureName, requesterId, requesterName, requesterCity, beneficiaryType, householdSize,
                status, createdAt, lastStatusChangeAt, hasActiveAssignment, false);
    }
}
