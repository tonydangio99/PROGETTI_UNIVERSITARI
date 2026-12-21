package it.unina.picus.catalog.web;

import it.unina.picus.catalog.application.CatalogService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

@Controller
@RequestMapping("/banco/catalogo")
@PreAuthorize("hasRole('BANCO')")
public class CatalogAdminController {

    private final CatalogService catalogService;

    public CatalogAdminController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @PostMapping
    public String addMeasure(
            @Valid @ModelAttribute("measureForm") MeasureForm form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Nome e categoria della misura sono obbligatori.");
            return "redirect:/catalogo";
        }
        try {
            catalogService.addMeasure(form.getName(), form.getCategory(), form.getDescription());
            redirectAttributes.addFlashAttribute("successMessage", "Misura aggiunta al catalogo con successo.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/catalogo";
    }

    @PostMapping("/{id}/edit")
    public String updateMeasure(
            @PathVariable UUID id,
            @Valid @ModelAttribute("measureForm") MeasureForm form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Errore di validazione: nome e categoria sono obbligatori.");
            return "redirect:/catalogo";
        }
        try {
            catalogService.updateMeasure(id, form.getName(), form.getCategory(), form.getDescription());
            redirectAttributes.addFlashAttribute("successMessage", "Misura aggiornata con successo.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/catalogo";
    }

    @PostMapping("/{id}/deactivate")
    public String deactivateMeasure(
            @PathVariable UUID id,
            RedirectAttributes redirectAttributes) {
        try {
            catalogService.deactivateMeasure(id);
            redirectAttributes.addFlashAttribute("successMessage", "Misura disattivata e rimossa dall'elenco attivo.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/catalogo";
    }
}