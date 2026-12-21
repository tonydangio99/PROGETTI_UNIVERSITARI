package it.unina.picus.communications.application;

import java.util.Locale;
import java.util.UUID;

/**
 * Metadati di un allegato di una comunicazione mostrati al destinatario e al Banco (ADR-031, US #89).
 */
public record AttachmentView(
        UUID fileId,
        String filename,
        String contentType,
        long sizeBytes
) {
    public String formattedSize() {
        if (sizeBytes < 1024) {
            return sizeBytes + " B";
        }
        if (sizeBytes < 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f KB", sizeBytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.2f MB", sizeBytes / (1024.0 * 1024.0));
    }
}
