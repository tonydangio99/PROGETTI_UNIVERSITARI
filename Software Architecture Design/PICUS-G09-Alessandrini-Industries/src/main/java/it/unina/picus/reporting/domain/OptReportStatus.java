package it.unina.picus.reporting.domain;

/**
 * Lifecycle of an OPT quarterly report (ADR-034): a draft, then submitted to the Banco.
 * A submitted report can be recompiled and re-sent within the OPT window (ADR-034), so
 * {@code INVIATA} is not a terminal state here; whether the report can still be changed
 * depends on the calendar, not on the status. Unlike the Operatore's quarterly report
 * there is no approval/rejection flow in this iteration.
 */
public enum OptReportStatus {
    BOZZA("Bozza"),
    INVIATA("Inviata");

    private final String label;

    OptReportStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
