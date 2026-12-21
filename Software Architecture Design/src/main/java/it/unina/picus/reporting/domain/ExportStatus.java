package it.unina.picus.reporting.domain;

/**
 * Stato del job di esportazione asincrona (ADR-030).
 */
public enum ExportStatus {
    IN_CORSO("Elaborazione in corso"),
    PRONTO("Pronto per il download"),
    FALLITO("Elaborazione non riuscita");

    private final String label;

    ExportStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean isRunning() {
        return this == IN_CORSO;
    }
}
