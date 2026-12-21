package it.unina.picus.audit.api;

/**
 * Azioni tracciate nel registro di audit append-only (ADR-029). Il registro è minimo: i tentativi di accesso
 * negati con gli avvisi dopo tentativi ripetuti (QS#28) e le esportazioni delle schede (#103),
 * non un audit completo delle azioni degli utenti.
 */
public enum AuditAction {
    /** Tentativo di leggere o modificare una risorsa di un altro utente (ADR-012, ADR-021, QS#28). */
    ACCESS_DENIED,
    /** Avviso al Banco dopo 5 accessi negati in 10 minuti dello stesso utente (QS#28). */
    SECURITY_ALERT_SENT,
    /** Esportazione delle schede trimestrali da parte del Banco (#103). */
    REPORT_EXPORTED
}
