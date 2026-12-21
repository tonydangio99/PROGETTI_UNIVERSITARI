package it.unina.picus.reporting.domain;

/** Lifecycle of a quarterly report (ADR-025). */
public enum ReportStatus {
    BOZZA("Bozza"),
    INVIATA("In attesa di valutazione"),
    RIFIUTATA("Rifiutata"),
    APPROVATA("Approvata");

    private final String label;

    ReportStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** The Operatore can change the report only while it is a draft or after the Banco rejected it. */
    public boolean isEditable() {
        return this == BOZZA || this == RIFIUTATA;
    }
}
