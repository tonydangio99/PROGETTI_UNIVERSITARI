package it.unina.picus.requests.application;

import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.BeneficiaryType;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Vista di un incarico per l'erogatore (OPT o Operatore) (US#21, US#68, ADR-017).
 * Mostra esclusivamente il proprio incarico, il comune della OPT richiedente e, se PROPOSTO,
 * gli slot liberi dell'erogatore per la misura richiesta (ADR-020).
 * {@code renounceable} è vero se l'erogatore può ancora rinunciare all'incarico accettato (US#90, ADR-032);
 * {@code providerReason} è la motivazione del rifiuto (US#68), della rinuncia (US#90) o della mancata
 * erogazione (US#92), se c'è stata.
 * {@code outcomeRecordable} è vero se l'appuntamento è finito e l'esito si può registrare (US#92);
 * {@code awaitingOutcome} è vero se l'incarico è accettato ma l'appuntamento non è ancora finito;
 * {@code suggestedMeasureName} è la misura suggerita con l'esito, se indicata.
 */
public record ProviderAssignmentView(
        UUID assignmentId,
        String measureName,
        String requesterCity,
        BeneficiaryType beneficiaryType,
        Integer householdSize,
        AssignmentStatus status,
        LocalDateTime proposedAt,
        LocalDateTime respondedAt,
        AppointmentView appointment,
        List<SlotOptionView> availableSlots,
        String requestDetails,
        boolean renounceable,
        String providerReason,
        boolean outcomeRecordable,
        boolean awaitingOutcome,
        String suggestedMeasureName
) {
    public ProviderAssignmentView(
            UUID assignmentId,
            String measureName,
            String requesterCity,
            BeneficiaryType beneficiaryType,
            Integer householdSize,
            AssignmentStatus status,
            LocalDateTime proposedAt,
            LocalDateTime respondedAt,
            AppointmentView appointment,
            List<SlotOptionView> availableSlots,
            String requestDetails,
            boolean renounceable,
            String providerReason) {
        this(assignmentId, measureName, requesterCity, beneficiaryType, householdSize, status,
                proposedAt, respondedAt, appointment, availableSlots, requestDetails, renounceable, providerReason,
                false, false, null);
    }

    public ProviderAssignmentView(
            UUID assignmentId,
            String measureName,
            String requesterCity,
            BeneficiaryType beneficiaryType,
            Integer householdSize,
            AssignmentStatus status,
            LocalDateTime proposedAt,
            LocalDateTime respondedAt,
            AppointmentView appointment,
            List<SlotOptionView> availableSlots,
            String requestDetails) {
        this(assignmentId, measureName, requesterCity, beneficiaryType, householdSize, status,
                proposedAt, respondedAt, appointment, availableSlots, requestDetails, false, null);
    }

    public ProviderAssignmentView(
            UUID assignmentId,
            String measureName,
            String requesterCity,
            BeneficiaryType beneficiaryType,
            Integer householdSize,
            AssignmentStatus status,
            LocalDateTime proposedAt,
            LocalDateTime respondedAt,
            AppointmentView appointment,
            List<SlotOptionView> availableSlots) {
        this(assignmentId, measureName, requesterCity, beneficiaryType, householdSize, status,
                proposedAt, respondedAt, appointment, availableSlots, null);
    }
}
