package it.unina.picus.reporting.application;

/**
 * Segnala che non esistono schede {@code APPROVATA} per il trimestre richiesto (US#40, ADR-030).
 */
public class NoExportDataException extends RuntimeException {
    public NoExportDataException(String message) {
        super(message);
    }
}
