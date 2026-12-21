package it.unina.picus.reporting.application;

import java.util.UUID;

/**
 * Evento pubblicato alla creazione del job di export e consumato {@code AFTER_COMMIT} (ADR-030).
 */
public record ExportJobRequestedEvent(UUID jobId) {
}
