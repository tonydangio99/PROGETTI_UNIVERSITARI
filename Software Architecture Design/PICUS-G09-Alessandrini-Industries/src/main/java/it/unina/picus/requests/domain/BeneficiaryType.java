package it.unina.picus.requests.domain;

/**
 * Tipologia di beneficiario per la richiesta di servizio (ADR-016).
 */
public enum BeneficiaryType {
    PERSONA("Persona singola"),
    NUCLEO("Nucleo familiare");

    private final String label;

    BeneficiaryType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
