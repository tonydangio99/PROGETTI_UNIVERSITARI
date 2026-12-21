package it.unina.picus.reporting.application;

import java.io.InputStream;

public record ExportDownload(
        String filename,
        String contentType,
        long sizeBytes,
        InputStream content) {
}
