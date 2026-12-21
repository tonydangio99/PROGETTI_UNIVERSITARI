package it.unina.picus.reporting.api;

import java.util.List;

/**
 * Query per il menu notifiche del Banco (ADR-003): le schede trimestrali in attesa
 * di valutazione, senza tipi interni del modulo reporting.
 */
public interface ReportsAwaitingReviewNotificationQueryService {

    /** Schede in attesa di valutazione del Banco, più recenti per prime. */
    List<PendingReviewReportNotificationDto> reportsAwaitingBancoReview();
}
