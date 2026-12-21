package it.unina.picus.files.api;

import java.io.InputStream;
import java.util.UUID;

/**
 * Servizio pubblico di memorizzazione file del modulo {@code files} (ADR-031).
 */
public interface FileStorageService {

    StoredFileDto store(String filename, String declaredContentType, InputStream content, FilePolicy policy);

    StoredFileDto metadata(UUID fileId);

    InputStream open(UUID fileId);

    void delete(UUID fileId);
}
