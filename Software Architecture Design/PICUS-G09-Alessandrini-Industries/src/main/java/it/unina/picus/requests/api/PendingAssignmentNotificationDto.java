package it.unina.picus.requests.api;

import java.time.LocalDateTime;

/**
 * Incarico appena proposto all'erogatore corrente, ridotto al necessario per una
 * voce del menu notifiche: misura, comune della OPT richiedente e data di proposta.
 * Solo gli incarichi in attesa di risposta appartengono a questo contratto.
 */
public record PendingAssignmentNotificationDto(
        String measureName,
        String requesterCity,
        LocalDateTime proposedAt
) {
}
