package it.unina.picus.requests.application;

import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.RequestStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Vista della richiesta per la OPT richiedente (US#27, ADR-017).
 * Non espone alcun incarico né alcun erogatore interpellato.
 * {@code awaitingReassignment} è vero se l'erogatore ha rinunciato e il Banco deve riassegnare
 * la richiesta: la OPT vede solo un avviso generico, senza nome né motivazione (ADR-032).
 * Per una richiesta completata la OPT vede l'esito ({@code EROGATA} o {@code NON_EROGATA}), l'eventuale
 * motivo della mancata erogazione e la misura suggerita, ma non l'erogatore (US#92, ADR-032).
 * {@code providerPhone} è il numero di telefono dell'erogatore dell'appuntamento
 * programmato, senza il suo nome: serve alla sede per contattarlo in caso di necessità.
 */
public record RequesterRequestView(
        UUID id,
        String measureName,
        BeneficiaryType beneficiaryType,
        Integer householdSize,
        RequestStatus status,
        LocalDateTime createdAt,
        LocalDateTime lastStatusChangeAt,
        boolean updatedSinceLastVisit,
        String rejectionReason,
        AppointmentView appointment,
        String details,
        boolean awaitingReassignment,
        AssignmentStatus outcome,
        String outcomeReason,
        UUID suggestedMeasureId,
        String suggestedMeasureName,
        String providerPhone
) {
    public RequesterRequestView(
            UUID id,
            String measureName,
            BeneficiaryType beneficiaryType,
            Integer householdSize,
            RequestStatus status,
            LocalDateTime createdAt,
            LocalDateTime lastStatusChangeAt,
            boolean updatedSinceLastVisit,
            String rejectionReason,
            AppointmentView appointment,
            String details,
            boolean awaitingReassignment) {
        this(id, measureName, beneficiaryType, householdSize, status, createdAt, lastStatusChangeAt,
                updatedSinceLastVisit, rejectionReason, appointment, details, awaitingReassignment,
                null, null, null, null, null);
    }

    public RequesterRequestView(
            UUID id,
            String measureName,
            BeneficiaryType beneficiaryType,
            Integer householdSize,
            RequestStatus status,
            LocalDateTime createdAt,
            LocalDateTime lastStatusChangeAt,
            boolean updatedSinceLastVisit,
            String rejectionReason,
            AppointmentView appointment,
            String details) {
        this(id, measureName, beneficiaryType, householdSize, status, createdAt, lastStatusChangeAt,
                updatedSinceLastVisit, rejectionReason, appointment, details, false);
    }

    public RequesterRequestView(
            UUID id,
            String measureName,
            BeneficiaryType beneficiaryType,
            Integer householdSize,
            RequestStatus status,
            LocalDateTime createdAt,
            LocalDateTime lastStatusChangeAt,
            boolean updatedSinceLastVisit,
            String rejectionReason,
            AppointmentView appointment) {
        this(id, measureName, beneficiaryType, householdSize, status, createdAt, lastStatusChangeAt,
                updatedSinceLastVisit, rejectionReason, appointment, null, false);
    }
}
