package it.unina.picus.reporting.api;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Scheda trimestrale dell'Operatore corrente rifiutata dal Banco, ridotta al
 * necessario per una voce del menu notifiche: periodo, collegamento e aggiornamento.
 */
public record RejectedReportNotificationDto(
        UUID reportId,
        String periodShortLabel,
        LocalDateTime updatedAt
) {
}
