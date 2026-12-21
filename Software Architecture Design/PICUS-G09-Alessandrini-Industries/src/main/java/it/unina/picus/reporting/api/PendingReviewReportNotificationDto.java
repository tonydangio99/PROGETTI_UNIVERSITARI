package it.unina.picus.reporting.api;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Scheda trimestrale in attesa di valutazione del Banco, ridotta al necessario per
 * una voce del menu notifiche: operatore, periodo, collegamento e data di invio.
 * Non contiene alcun dato personale cifrato (ADR-027, ADR-028).
 */
public record PendingReviewReportNotificationDto(
        UUID reportId,
        String operatorName,
        String periodShortLabel,
        LocalDateTime submittedAt
) {
}
