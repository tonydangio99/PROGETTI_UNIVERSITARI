package it.unina.picus.requests.application;

import java.util.List;

/**
 * Dettaglio della richiesta per il Banco (US#35, ADR-017): tutti i dati,
 * compreso lo storico degli incarichi in ordine cronologico.
 */
public record BancoRequestDetailView(
        BancoRequestSummaryView summary,
        String rejectionReason,
        AppointmentView appointment,
        List<AssignmentHistoryItem> assignments,
        String details
) {
    public BancoRequestDetailView(
            BancoRequestSummaryView summary,
            String rejectionReason,
            AppointmentView appointment,
            List<AssignmentHistoryItem> assignments) {
        this(summary, rejectionReason, appointment, assignments, null);
    }
}
