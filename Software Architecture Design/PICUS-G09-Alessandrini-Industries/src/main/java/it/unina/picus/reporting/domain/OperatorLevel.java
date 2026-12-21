package it.unina.picus.reporting.domain;

/** "Area livello operatore o equivalente" of the quarterly report (ADR-025). */
public enum OperatorLevel {
    C3("Livello C3"),
    D1("Livello D1"),
    D2("Livello D2"),
    D3("Livello D3"),
    E1("Livello E1"),
    E2("Livello E2");

    private final String label;

    OperatorLevel(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
