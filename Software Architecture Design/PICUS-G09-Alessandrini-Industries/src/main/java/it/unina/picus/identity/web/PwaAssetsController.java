package it.unina.picus.identity.web;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/**
 * Serve gli asset PWA (manifest e service worker) con i content-type corretti:
 * il resource handler statico di default serve {@code .webmanifest} come
 * {@code application/octet-stream}, che può far rifiutare il manifest ai browser.
 * I percorsi sono pubblici (vedi SecurityConfig: servono prima del login).
 */
@RestController
public class PwaAssetsController {

    @GetMapping(value = "/manifest.webmanifest", produces = "application/manifest+json")
    public ResponseEntity<byte[]> manifest() throws IOException {
        return ResponseEntity.ok()
                .contentType(MediaType.valueOf("application/manifest+json"))
                .body(readStatic("static/manifest.webmanifest"));
    }

    @GetMapping(value = "/service-worker.js", produces = "text/javascript")
    public ResponseEntity<byte[]> serviceWorker() throws IOException {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.valueOf("text/javascript"));
        // Niente cache lunga sullo script: gli aggiornamenti del worker devono
        // essere rilevati subito dal browser (la cache interna la gestisce lo SW).
        headers.setCacheControl(CacheControl.noCache().getHeaderValue());
        return ResponseEntity.ok()
                .headers(headers)
                .body(readStatic("static/service-worker.js"));
    }

    private static byte[] readStatic(String classpathPath) throws IOException {
        try (InputStream in = new ClassPathResource(classpathPath).getInputStream()) {
            return in.readAllBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("Asset PWA non trovato: " + classpathPath, ex);
        }
    }
}
