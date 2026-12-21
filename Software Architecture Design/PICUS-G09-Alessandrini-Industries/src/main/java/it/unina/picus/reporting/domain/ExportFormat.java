package it.unina.picus.reporting.domain;

/**
 * Formati supportati per l'esportazione aggregata della rendicontazione (US#40, ADR-030).
 */
public enum ExportFormat {
    CSV("CSV (.csv)", "text/csv", "text/csv; charset=UTF-8", ".csv"),
    XLSX("Excel (.xlsx)",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            ".xlsx");

    private final String label;
    private final String contentType;
    private final String downloadContentType;
    private final String extension;

    ExportFormat(String label, String contentType, String downloadContentType, String extension) {
        this.label = label;
        this.contentType = contentType;
        this.downloadContentType = downloadContentType;
        this.extension = extension;
    }

    public String getLabel() {
        return label;
    }

    public String getContentType() {
        return contentType;
    }

    public String getDownloadContentType() {
        return downloadContentType;
    }

    public String getExtension() {
        return extension;
    }

    public String filenameFor(ReportingPeriod period) {
        return "rendicontazione-" + period.code() + extension;
    }

    /**
     * Parses a format parameter; defaults to {@link #CSV} when null or blank (ADR-030).
     */
    public static ExportFormat fromParam(String raw) {
        if (raw == null || raw.isBlank()) {
            return CSV;
        }
        try {
            return ExportFormat.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Formato di esportazione non valido: " + raw);
        }
    }
}
