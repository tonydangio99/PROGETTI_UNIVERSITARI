package it.unina.picus.reporting.domain;

/** "Tipologia contrattuale" of the quarterly report (ADR-025). */
public enum ContractType {
    FULL_TIME_INDETERMINATO("Dipendente full time - indeterminato"),
    PART_TIME_INDETERMINATO("Dipendente part-time - indeterminato"),
    FULL_TIME_DETERMINATO("Dipendente full time - determinato"),
    PART_TIME_DETERMINATO("Dipendente part-time - determinato"),
    CO_CO_CO("Contratto Co.Co.Co."),
    PRESTAZIONE_OPERA("Contratto di Prestazione d'opera"),
    PRESTAZIONE_OCCASIONALE("Prestazione occasionale");

    private final String label;

    ContractType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
