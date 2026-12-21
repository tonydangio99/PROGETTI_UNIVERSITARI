package it.unina.picus.reporting.application;

/** The period is not open for new drafts or first submissions (ADR-025, "Periodi compilabili"). */
public class ReportingPeriodClosedException extends RuntimeException {

    public ReportingPeriodClosedException(String message) {
        super(message);
    }
}
