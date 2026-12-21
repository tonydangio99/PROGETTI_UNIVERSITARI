package it.unina.picus.identity.application;

import it.unina.picus.files.api.FilePolicy;
import it.unina.picus.files.api.FileStorageService;
import it.unina.picus.files.api.InvalidFileException;
import it.unina.picus.files.api.StoredFileDto;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Gestione della foto profilo degli account (ADR-031, US #88).
 */
@Service
public class ProfilePhotoService {

    public static final int AVATAR_SIZE = 256;
    private static final Logger log = LoggerFactory.getLogger(ProfilePhotoService.class);
    private static final int BUFFER_SIZE = 8192;

    private final CurrentUserProvider currentUserProvider;
    private final UserAccountRepository userAccountRepository;
    private final FileStorageService fileStorageService;

    public ProfilePhotoService(CurrentUserProvider currentUserProvider,
                               UserAccountRepository userAccountRepository,
                               FileStorageService fileStorageService) {
        this.currentUserProvider = currentUserProvider;
        this.userAccountRepository = userAccountRepository;
        this.fileStorageService = fileStorageService;
    }

    @Transactional
    public void uploadOwnPhoto(String filename, String declaredContentType, InputStream content) {
        String safeName = (filename == null || filename.isBlank()) ? "avatar" : filename.trim();
        if (content == null) {
            throw new InvalidFileException(safeName, "Nessun file selezionato");
        }

        byte[] rawBytes = readUpToLimit(safeName, content, FilePolicy.PROFILE_PHOTO.maxBytes());
        if (rawBytes.length == 0) {
            throw new InvalidFileException(safeName, "Il file è vuoto");
        }

        String targetFormat = detectImageFormat(rawBytes, safeName);
        byte[] normalizedBytes = decodeResizeAndReencode(rawBytes, targetFormat, safeName);
        String targetMime = "png".equals(targetFormat) ? "image/png" : "image/jpeg";

        UUID userId = currentUserProvider.currentUserId();
        UserAccount account = userAccountRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Account non trovato: " + userId));
        UUID previousFileId = account.getAvatarFileId();

        StoredFileDto stored = fileStorageService.store(
                safeName,
                targetMime,
                new ByteArrayInputStream(normalizedBytes),
                FilePolicy.PROFILE_PHOTO
        );

        userAccountRepository.save(account.withAvatarFileId(stored.id()));

        if (previousFileId != null && !previousFileId.equals(stored.id())) {
            fileStorageService.delete(previousFileId);
        }

        log.info("AUDIT | event=PROFILE_PHOTO_UPDATED | accountId={} | fileId={}", userId, stored.id());
    }

    @Transactional
    public void removeOwnPhoto() {
        UUID userId = currentUserProvider.currentUserId();
        UserAccount account = userAccountRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Account non trovato: " + userId));

        UUID previousFileId = account.getAvatarFileId();
        if (previousFileId == null) {
            return;
        }

        userAccountRepository.save(account.withAvatarFileId(null));
        fileStorageService.delete(previousFileId);
        log.info("AUDIT | event=PROFILE_PHOTO_REMOVED | accountId={}", userId);
    }

    @Transactional(readOnly = true)
    public Optional<PhotoContent> loadOwnPhoto() {
        UUID userId = currentUserProvider.currentUserId();
        UserAccount account = userAccountRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Account non trovato: " + userId));
        return loadPhotoForAccount(account);
    }

    @Transactional(readOnly = true)
    public Optional<PhotoContent> loadUserPhoto(UUID targetUserId) {
        Objects.requireNonNull(targetUserId, "targetUserId obbligatorio");
        UUID viewerId = currentUserProvider.currentUserId();
        Role viewerRole = currentUserProvider.currentRole();

        UserAccount target = userAccountRepository.findById(targetUserId)
                .orElseThrow(() -> new AccessDeniedException("Utente non trovato"));

        boolean allowed = viewerRole == Role.BANCO
                || target.getId().equals(viewerId)
                || target.getRole() == Role.BANCO;
        if (!allowed) {
            throw new AccessDeniedException("Accesso negato alla foto profilo");
        }

        return loadPhotoForAccount(target);
    }

    private Optional<PhotoContent> loadPhotoForAccount(UserAccount account) {
        UUID fileId = account.getAvatarFileId();
        if (fileId == null) {
            return Optional.empty();
        }
        StoredFileDto metadata = fileStorageService.metadata(fileId);
        try (InputStream in = fileStorageService.open(fileId)) {
            return Optional.of(new PhotoContent(in.readAllBytes(), metadata.contentType()));
        } catch (IOException ex) {
            throw new IllegalStateException("Impossibile leggere la foto profilo: " + fileId, ex);
        }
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
                    throw new InvalidFileException(filename, "L'immagine supera il limite massimo di 2 MB");
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } catch (IOException ex) {
            throw new InvalidFileException(filename, "Impossibile leggere il file caricato");
        }
    }

    private static String detectImageFormat(byte[] data, String filename) {
        if (data.length >= 8
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47
                && data[4] == 0x0D
                && data[5] == 0x0A
                && data[6] == 0x1A
                && data[7] == 0x0A) {
            return "png";
        }
        if (data.length >= 3
                && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xD8
                && (data[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        throw new InvalidFileException(filename, "Tipo di file non ammesso (sono consentiti solo PNG e JPEG)");
    }

    private static byte[] decodeResizeAndReencode(byte[] rawBytes, String format, String filename) {
        BufferedImage source;
        try {
            source = ImageIO.read(new ByteArrayInputStream(rawBytes));
        } catch (IOException ex) {
            throw new InvalidFileException(filename, "Immagine danneggiata o non leggibile");
        }
        if (source == null || source.getWidth() <= 0 || source.getHeight() <= 0) {
            throw new InvalidFileException(filename, "Immagine danneggiata o non valida");
        }

        int side = Math.min(source.getWidth(), source.getHeight());
        int cropX = (source.getWidth() - side) / 2;
        int cropY = (source.getHeight() - side) / 2;

        int imageType = "png".equals(format) ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage resized = new BufferedImage(AVATAR_SIZE, AVATAR_SIZE, imageType);
        Graphics2D g = resized.createGraphics();
        try {
            if ("jpg".equals(format)) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, AVATAR_SIZE, AVATAR_SIZE);
            }
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(
                    source,
                    0, 0, AVATAR_SIZE, AVATAR_SIZE,
                    cropX, cropY, cropX + side, cropY + side,
                    null
            );
        } finally {
            g.dispose();
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            boolean written = ImageIO.write(resized, format, out);
            if (!written) {
                throw new InvalidFileException(filename, "Impossibile codificare l'immagine");
            }
        } catch (IOException ex) {
            throw new InvalidFileException(filename, "Impossibile codificare l'immagine");
        }
        return out.toByteArray();
    }

    public record PhotoContent(byte[] data, String contentType) {}
}
