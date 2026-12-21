package it.unina.picus.reporting.domain;

/** The report was already submitted: the Operatore can change it again only after a rejection (ADR-025). */
public class ReportNotEditableException extends RuntimeException {

    public ReportNotEditableException() {
        super("La scheda è già stata inviata e non può essere modificata");
    }
}
