package it.unina.picus.requests.application;

import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.requests.domain.AssignmentStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Un incarico nello storico della richiesta visto dal Banco (ADR-017):
 * a chi è stata proposta la richiesta e con quale esito.
 * {@code providerType} è null se l'erogatore non è più attivo.
 * {@code providerReason} e {@code closedAt} sono valorizzati se l'erogatore ha rifiutato la proposta
 * (US#68), ha rinunciato all'incarico (US#90, US#93, ADR-032) o ha registrato l'esito (US#92): in quest'ultimo
 * caso {@code providerReason} è il motivo della mancata erogazione e {@code suggestedMeasureName} la misura
 * suggerita come passo successivo, se indicata.
 * {@code providerPhone} è il numero di telefono dell'erogatore, se presente.
 */
public record AssignmentHistoryItem(
        UUID assignmentId,
        UUID providerId,
        String providerName,
        RecipientType providerType,
        AssignmentStatus status,
        LocalDateTime proposedAt,
        LocalDateTime respondedAt,
        AppointmentView appointment,
        String providerReason,
        LocalDateTime closedAt,
        OperatorCategory operatorCategory,
        String suggestedMeasureName,
        String providerPhone
) {
    public AssignmentHistoryItem(UUID assignmentId,
                                 UUID providerId,
                                 String providerName,
                                 RecipientType providerType,
                                 AssignmentStatus status,
                                 LocalDateTime proposedAt,
                                 LocalDateTime respondedAt,
                                 AppointmentView appointment,
                                 String providerReason,
                                 LocalDateTime closedAt,
                                 OperatorCategory operatorCategory) {
        this(assignmentId, providerId, providerName, providerType, status, proposedAt, respondedAt,
                appointment, providerReason, closedAt, operatorCategory, null, null);
    }

    public AssignmentHistoryItem(UUID assignmentId,
                                 UUID providerId,
                                 String providerName,
                                 RecipientType providerType,
                                 AssignmentStatus status,
                                 LocalDateTime proposedAt,
                                 LocalDateTime respondedAt,
                                 AppointmentView appointment,
                                 String providerReason,
                                 LocalDateTime closedAt) {
        this(assignmentId, providerId, providerName, providerType, status, proposedAt, respondedAt,
                appointment, providerReason, closedAt, null, null, null);
    }

    public AssignmentHistoryItem(UUID assignmentId,
                                 UUID providerId,
                                 String providerName,
                                 RecipientType providerType,
                                 AssignmentStatus status,
                                 LocalDateTime proposedAt,
                                 LocalDateTime respondedAt,
                                 AppointmentView appointment) {
        this(assignmentId, providerId, providerName, providerType, status, proposedAt, respondedAt,
                appointment, null, null, null, null, null);
    }

    /**
     * Etichetta del ruolo dell'erogatore: "OPT" per una OPT, altrimenti il ruolo specifico
     * dell'Operatore (interno/esterno al Banco o esterno di una OPT), come negli account.
     */
    public String providerTypeLabel() {
        return OperatorCategory.labelFor(providerType, operatorCategory, providerName);
    }
}
