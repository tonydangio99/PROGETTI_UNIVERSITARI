package it.unina.picus.audit.api;

/**
 * Esito di un evento registrato in {@code audit_events} (ADR-029, #103).
 */
public enum AuditOutcome {
    SUCCESS,
    DENIED,
    FAILURE
}
