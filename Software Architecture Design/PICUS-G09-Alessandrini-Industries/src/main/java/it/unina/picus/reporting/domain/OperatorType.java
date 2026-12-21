package it.unina.picus.reporting.domain;

/** "Tipologia di operatore" of the quarterly report (ADR-025). */
public enum OperatorType {
    ASSISTENTE_SOCIALE("Assistente sociale"),
    PSICOLOGO("Psicologo"),
    MEDIATORE_SOCIO_CULTURALE("Mediatore Socio Culturale");

    private final String label;

    OperatorType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
