package it.unina.picus.files.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Metadati di un file salvato nel modulo {@code files} (ADR-031).
 */
public record StoredFileDto(
        UUID id,
        String filename,
        String contentType,
        long sizeBytes,
        String sha256,
        Instant createdAt
) {}
