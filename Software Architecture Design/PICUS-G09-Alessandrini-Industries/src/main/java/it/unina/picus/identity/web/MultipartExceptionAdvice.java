package it.unina.picus.identity.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@ControllerAdvice
public class MultipartExceptionAdvice {

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String handleMaxUploadSize(HttpServletRequest request, RedirectAttributes redirectAttributes) {
        String uri = request.getRequestURI();
        if (uri != null && uri.startsWith("/profilo/foto")) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "L'immagine supera il limite massimo consentito di 2 MB.");
            return "redirect:/area-personale";
        }
        if (uri != null && uri.startsWith("/banco/comunicazioni")) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Gli allegati superano la dimensione massima consentita (10 MB per file).");
            return "redirect:/banco/comunicazioni/nuova";
        }
        redirectAttributes.addFlashAttribute("errorMessage",
                "Il file caricato supera la dimensione massima consentita.");
        return "redirect:/dashboard";
    }

    @ExceptionHandler(MultipartException.class)
    public String handleMultipartError(HttpServletRequest request, RedirectAttributes redirectAttributes) {
        String uri = request.getRequestURI();
        if (uri != null && uri.startsWith("/profilo/foto")) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Errore durante il caricamento dell'immagine. Riprova con un file PNG o JPEG valido.");
            return "redirect:/area-personale";
        }
        if (uri != null && uri.startsWith("/banco/comunicazioni")) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Errore durante il caricamento degli allegati. Riprova.");
            return "redirect:/banco/comunicazioni/nuova";
        }
        redirectAttributes.addFlashAttribute("errorMessage",
                "Errore durante il caricamento del file.");
        return "redirect:/dashboard";
    }
}
