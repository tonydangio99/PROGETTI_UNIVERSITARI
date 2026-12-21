package it.unina.picus.identity.web;

import it.unina.picus.files.api.InvalidFileException;
import it.unina.picus.identity.application.ProfilePhotoService;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.UUID;

/**
 * Rotte per la visualizzazione, il caricamento e la rimozione della foto profilo (ADR-031, US #88).
 */
@Controller
public class ProfilePhotoController {

    private static final String DEFAULT_AVATAR_PATH = "static/images/default-avatar.svg";
    private static final MediaType SVG_MEDIA_TYPE = MediaType.valueOf("image/svg+xml");

    private final ProfilePhotoService profilePhotoService;

    public ProfilePhotoController(ProfilePhotoService profilePhotoService) {
        this.profilePhotoService = profilePhotoService;
    }

    @GetMapping("/profilo/foto")
    public ResponseEntity<byte[]> getOwnPhoto() {
        return toPhotoResponse(profilePhotoService.loadOwnPhoto());
    }

    @GetMapping("/utenti/{id}/foto")
    public ResponseEntity<byte[]> getUserPhoto(@PathVariable("id") UUID userId) {
        try {
            return toPhotoResponse(profilePhotoService.loadUserPhoto(userId));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/profilo/foto")
    public String uploadOwnPhoto(@RequestParam(value = "file", required = false) MultipartFile file,
                                 RedirectAttributes redirectAttributes) {
        if (file == null || file.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Seleziona un'immagine PNG o JPEG da caricare.");
            return "redirect:/area-personale";
        }
        try (InputStream in = file.getInputStream()) {
            profilePhotoService.uploadOwnPhoto(file.getOriginalFilename(), file.getContentType(), in);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Immagine del profilo aggiornata con successo.");
        } catch (InvalidFileException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (IOException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Impossibile leggere il file selezionato.");
        }
        return "redirect:/area-personale";
    }

    @PostMapping("/profilo/foto/rimuovi")
    public String removeOwnPhoto(RedirectAttributes redirectAttributes) {
        profilePhotoService.removeOwnPhoto();
        redirectAttributes.addFlashAttribute("successMessage",
                "Immagine del profilo rimossa con successo.");
        return "redirect:/area-personale";
    }

    private ResponseEntity<byte[]> toPhotoResponse(Optional<ProfilePhotoService.PhotoContent> content) {
        if (content.isPresent()) {
            ProfilePhotoService.PhotoContent photo = content.get();
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(photo.contentType()))
                    .cacheControl(CacheControl.noStore())
                    .header("X-Content-Type-Options", "nosniff")
                    .body(photo.data());
        }
        byte[] defaultBytes = loadDefaultAvatar();
        return ResponseEntity.ok()
                .contentType(SVG_MEDIA_TYPE)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(defaultBytes.length))
                .header("X-Content-Type-Options", "nosniff")
                .body(defaultBytes);
    }

    private static byte[] loadDefaultAvatar() {
        ClassPathResource resource = new ClassPathResource(DEFAULT_AVATAR_PATH);
        try (InputStream in = resource.getInputStream()) {
            return in.readAllBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("Immagine predefinita del profilo non trovata: " + DEFAULT_AVATAR_PATH, ex);
        }
    }
}
