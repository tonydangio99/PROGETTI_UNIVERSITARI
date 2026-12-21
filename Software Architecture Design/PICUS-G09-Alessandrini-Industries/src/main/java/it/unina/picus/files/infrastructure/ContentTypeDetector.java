package it.unina.picus.files.infrastructure;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Rileva il tipo MIME reale dal contenuto binario del file (magic bytes),
 * ignorando l'estensione del nome file e l'header Content-Type dichiarato (ADR-031).
 */
final class ContentTypeDetector {

    private static final String MIME_PNG = "image/png";
    private static final String MIME_JPEG = "image/jpeg";
    private static final String MIME_PDF = "application/pdf";
    private static final String MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String MIME_ODT = "application/vnd.oasis.opendocument.text";
    private static final String MIME_CSV = "text/csv";
    private static final String MIME_OCTET_STREAM = "application/octet-stream";

    private ContentTypeDetector() {
    }

    static String detect(byte[] data, String declaredContentType) {
        if (data == null || data.length == 0) {
            return MIME_OCTET_STREAM;
        }
        if (isPng(data)) {
            return MIME_PNG;
        }
        if (isJpeg(data)) {
            return MIME_JPEG;
        }
        if (isPdf(data)) {
            return MIME_PDF;
        }
        if (isZip(data)) {
            return detectZipFormat(data);
        }
        if (MIME_CSV.equalsIgnoreCase(declaredContentType) && isPlainText(data)) {
            return MIME_CSV;
        }
        return MIME_OCTET_STREAM;
    }

    private static boolean isPng(byte[] data) {
        return data.length >= 8
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47
                && data[4] == 0x0D
                && data[5] == 0x0A
                && data[6] == 0x1A
                && data[7] == 0x0A;
    }

    private static boolean isJpeg(byte[] data) {
        return data.length >= 3
                && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xD8
                && (data[2] & 0xFF) == 0xFF;
    }

    private static boolean isPdf(byte[] data) {
        return data.length >= 5
                && data[0] == '%'
                && data[1] == 'P'
                && data[2] == 'D'
                && data[3] == 'F'
                && data[4] == '-';
    }

    private static boolean isZip(byte[] data) {
        return data.length >= 4
                && data[0] == 0x50
                && data[1] == 0x4B
                && data[2] == 0x03
                && data[3] == 0x04;
    }

    private static String detectZipFormat(byte[] data) {
        boolean hasContentTypes = false;
        boolean hasWordDir = false;
        boolean hasXlDir = false;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                if ("mimetype".equals(name)) {
                    byte[] buf = zis.readNBytes(64);
                    String mimetype = new String(buf, StandardCharsets.UTF_8).trim();
                    if (MIME_ODT.equals(mimetype)) {
                        return MIME_ODT;
                    }
                } else if ("[Content_Types].xml".equals(name)) {
                    hasContentTypes = true;
                } else if (name.startsWith("word/")) {
                    hasWordDir = true;
                } else if (name.startsWith("xl/")) {
                    hasXlDir = true;
                }
            }
        } catch (IOException ex) {
            return MIME_OCTET_STREAM;
        }
        if (hasContentTypes && hasWordDir) {
            return MIME_DOCX;
        }
        if (hasContentTypes && hasXlDir) {
            return MIME_XLSX;
        }
        return "application/zip";
    }

    private static boolean isPlainText(byte[] data) {
        int limit = Math.min(data.length, 4096);
        for (int i = 0; i < limit; i++) {
            int b = data[i] & 0xFF;
            if (b == 0x00) {
                return false;
            }
        }
        return true;
    }
}
