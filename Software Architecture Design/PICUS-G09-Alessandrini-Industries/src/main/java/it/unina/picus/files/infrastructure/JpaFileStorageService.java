package it.unina.picus.files.infrastructure;

import it.unina.picus.files.api.FilePolicy;
import it.unina.picus.files.api.FileStorageService;
import it.unina.picus.files.api.InvalidFileException;
import it.unina.picus.files.api.StoredFileDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

/**
 * Implementazione PostgreSQL/JPA di {@link FileStorageService} (ADR-031).
 */
@Service
public class JpaFileStorageService implements FileStorageService {

    private static final int BUFFER_SIZE = 8192;

    private final SpringDataStoredFileRepository fileRepository;
    private final SpringDataStoredFileContentRepository contentRepository;

    public JpaFileStorageService(SpringDataStoredFileRepository fileRepository,
                                 SpringDataStoredFileContentRepository contentRepository) {
        this.fileRepository = fileRepository;
        this.contentRepository = contentRepository;
    }

    @Override
    @Transactional
    public StoredFileDto store(String filename, String declaredContentType, InputStream content, FilePolicy policy) {
        Objects.requireNonNull(policy, "FilePolicy obbligatoria");
        String safeFilename = sanitizeFilename(filename);
        if (content == null) {
            throw new InvalidFileException(safeFilename, "Contenuto del file mancante");
        }

        byte[] bytes = readUpToLimit(safeFilename, content, policy.maxBytes());
        if (bytes.length == 0) {
            throw new InvalidFileException(safeFilename, "Il file è vuoto");
        }

        String detectedContentType = ContentTypeDetector.detect(bytes, declaredContentType);
        if (!policy.isAllowedContentType(detectedContentType)) {
            throw new InvalidFileException(safeFilename, "Tipo di file non ammesso");
        }

        UUID fileId = UUID.randomUUID();
        Instant now = Instant.now();
        String sha256 = sha256Hex(bytes);

        StoredFileEntity metadataEntity = new StoredFileEntity(
                fileId,
                safeFilename,
                detectedContentType,
                bytes.length,
                sha256,
                now
        );
        StoredFileContentEntity contentEntity = new StoredFileContentEntity(fileId, bytes);

        fileRepository.save(metadataEntity);
        contentRepository.save(contentEntity);

        return toDto(metadataEntity);
    }

    @Override
    @Transactional(readOnly = true)
    public StoredFileDto metadata(UUID fileId) {
        Objects.requireNonNull(fileId, "fileId obbligatorio");
        return fileRepository.findById(fileId)
                .map(JpaFileStorageService::toDto)
                .orElseThrow(() -> new IllegalArgumentException("File non trovato: " + fileId));
    }

    @Override
    @Transactional(readOnly = true)
    public InputStream open(UUID fileId) {
        Objects.requireNonNull(fileId, "fileId obbligatorio");
        StoredFileContentEntity entity = contentRepository.findById(fileId)
                .orElseThrow(() -> new IllegalArgumentException("Contenuto file non trovato: " + fileId));
        return new ByteArrayInputStream(entity.getData());
    }

    @Override
    @Transactional
    public void delete(UUID fileId) {
        if (fileId == null) {
            return;
        }
        contentRepository.deleteById(fileId);
        fileRepository.deleteById(fileId);
    }

    private static byte[] readUpToLimit(String filename, InputStream content, long maxBytes) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[BUFFER_SIZE];
        long total = 0;
        try {
            int read;
            while ((read = content.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new InvalidFileException(filename, "Dimensione massima superata");
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } catch (IOException ex) {
            throw new InvalidFileException(filename, "Impossibile leggere il file");
        }
    }

    private static String sanitizeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "file";
        }
        String base = filename.replace('\\', '/');
        int lastSlash = base.lastIndexOf('/');
        if (lastSlash >= 0) {
            base = base.substring(lastSlash + 1);
        }
        base = base.trim();
        if (base.isEmpty()) {
            return "file";
        }
        return base.length() > 255 ? base.substring(0, 255) : base;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algoritmo SHA-256 non disponibile", ex);
        }
    }

    private static StoredFileDto toDto(StoredFileEntity entity) {
        return new StoredFileDto(
                entity.getId(),
                entity.getFilename(),
                entity.getContentType(),
                entity.getSizeBytes(),
                entity.getSha256(),
                entity.getCreatedAt()
        );
    }
}
