package it.unina.picus.reporting.api;

import java.util.List;

/**
 * Query per il menu notifiche dell'Operatore (ADR-003): le sue schede trimestrali
 * rifiutate dal Banco, senza tipi interni del modulo reporting.
 */
public interface RejectedReportsNotificationQueryService {

    /** Schede rifiutate dell'Operatore corrente, più recenti per prime. */
    List<RejectedReportNotificationDto> rejectedReportsForCurrentOperator();
}
