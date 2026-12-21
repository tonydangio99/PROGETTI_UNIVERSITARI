package it.unina.picus.files.api;

/**
 * Eccezione di validazione lanciata quando un file caricato non rispetta la {@link FilePolicy} (ADR-031).
 */
public class InvalidFileException extends RuntimeException {

    private final String filename;
    private final String reason;

    public InvalidFileException(String filename, String reason) {
        super(formatMessage(filename, reason));
        this.filename = filename;
        this.reason = reason;
    }

    public String getFilename() {
        return filename;
    }

    public String getReason() {
        return reason;
    }

    private static String formatMessage(String filename, String reason) {
        if (filename == null || filename.isBlank()) {
            return reason;
        }
        return filename + ": " + reason;
    }
}
