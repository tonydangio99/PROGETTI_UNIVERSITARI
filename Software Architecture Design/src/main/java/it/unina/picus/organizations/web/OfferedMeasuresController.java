package it.unina.picus.organizations.web;

import it.unina.picus.organizations.application.OrganizationService;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Set;
import java.util.UUID;

/**
 * US#9: dedicated page where the OPT or the Operatore declares the catalog
 * measures it offers ("Dichiarazione Misure" card/topbar entry),
 * instead of a section of the personal area.
 */
@Controller
@RequestMapping("/dichiarazione-misure")
@PreAuthorize("hasAnyRole('OPT', 'OPERATORE')")
public class OfferedMeasuresController {

    private final OrganizationService organizationService;

    public OfferedMeasuresController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public String showOfferedMeasures(Model model) {
        model.addAttribute("offerableMeasures", organizationService.selectableMeasures());
        model.addAttribute("offeredMeasureIds", organizationService.getCurrentOfferedMeasureIds());
        return "organizations/dichiarazione-misure";
    }

    /**
     * No box selected means "no measure offered".
     */
    @PostMapping
    public String updateOfferedMeasures(@RequestParam(name = "measureIds", required = false) Set<UUID> measureIds,
                                        RedirectAttributes redirectAttributes) {
        try {
            organizationService.declareCurrentOfferedMeasures(measureIds != null ? measureIds : Set.of());
            redirectAttributes.addFlashAttribute("measuresSuccessMessage",
                    "Misure offerte aggiornate: il Banco le vede subito nella ricerca di OPT e Operatori.");
        } catch (ObjectOptimisticLockingFailureException ex) {
            redirectAttributes.addFlashAttribute("measuresErrorMessage",
                    "Il profilo è stato modificato nel frattempo: ricarica la pagina e riprova.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirectAttributes.addFlashAttribute("measuresErrorMessage", ex.getMessage());
        }
        return "redirect:/dichiarazione-misure#misure-offerte";
    }
}
