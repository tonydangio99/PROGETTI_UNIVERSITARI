package it.unina.picus.reporting.application;

/**
 * Segnala che la coda dell'executor dedicato è satura ({@code TaskRejectedException}, ADR-030).
 */
public class ExportQueueFullException extends RuntimeException {
    public ExportQueueFullException(String message, Throwable cause) {
        super(message, cause);
    }
}
