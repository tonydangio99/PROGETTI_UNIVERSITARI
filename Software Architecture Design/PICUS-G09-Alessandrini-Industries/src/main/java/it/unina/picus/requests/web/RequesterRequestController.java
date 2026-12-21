package it.unina.picus.requests.web;

import it.unina.picus.requests.application.RequestService;
import it.unina.picus.requests.domain.BeneficiaryType;
import jakarta.validation.Valid;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

/**
 * Controller lato OPT richiedente (US#11 invio richiesta, US#27 monitoraggio stato e US#29 annullamento) (ADR-021).
 */
@Controller
@RequestMapping("/richieste")
@PreAuthorize("hasRole('OPT')")
public class RequesterRequestController {

    static final String LIST_VIEW = "requests/list";
    static final String FORM_VIEW = "requests/new";
    static final String SUCCESS_MESSAGE = "Richiesta inviata al Banco con successo";
    static final String CANCEL_SUCCESS_MESSAGE = "Richiesta annullata";
    static final String CONCURRENCY_ERROR_MESSAGE = "La richiesta è stata modificata nel frattempo: ricarica la pagina";

    private final RequestService requestService;

    public RequesterRequestController(RequestService requestService) {
        this.requestService = requestService;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("requests", requestService.getRequestsForCurrentOpt());
        // Il controllerAdvice gira prima del metodo: ricalcoliamo dopo il markSeen per aggiornare il badge subito.
        model.addAttribute("updatedRequestsCount", requestService.countUnseenRequestsForCurrentOpt());
        return LIST_VIEW;
    }

    /**
     * Con {@code measureId} la misura è già selezionata: è il link "Richiedi questa misura"
     * della misura suggerita dall'erogatore con l'esito (US#92, ADR-032, US#11).
     */
    @GetMapping("/nuova")
    public String newForm(@RequestParam(required = false) UUID measureId, Model model) {
        NewRequestForm form = new NewRequestForm();
        form.setMeasureId(measureId);
        model.addAttribute("form", form);
        return showForm(model);
    }

    @PostMapping("/nuova")
    public String submit(@Valid @ModelAttribute("form") NewRequestForm form,
                         BindingResult errors,
                         Model model,
                         RedirectAttributes redirect) {
        if (form.getBeneficiaryType() == BeneficiaryType.PERSONA) {
            form.setHouseholdSize(null);
        }
        if (errors.hasErrors()) {
            return showForm(model);
        }

        try {
            requestService.submitRequest(
                    form.getMeasureId(), form.getBeneficiaryType(), form.getHouseholdSize(), form.getDetails());
        } catch (IllegalArgumentException e) {
            errors.rejectValue("measureId", "invalid", e.getMessage());
            return showForm(model);
        }

        redirect.addFlashAttribute("successMessage", SUCCESS_MESSAGE);
        return "redirect:/richieste";
    }

    /**
     * Cancels a request owned by the current OPT requester (US#29, ADR-017, ADR-020, ADR-021).
     * The id is bound as String so a malformed id yields the same 404 as a missing one (ADR-012).
     */
    @PostMapping("/{id}/annulla")
    public String cancel(@PathVariable String id, RedirectAttributes redirect) {
        try {
            requestService.cancelAsRequester(id);
            redirect.addFlashAttribute("successMessage", CANCEL_SUCCESS_MESSAGE);
        } catch (ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute("errorMessage", CONCURRENCY_ERROR_MESSAGE);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/richieste";
    }

    private String showForm(Model model) {
        model.addAttribute("measures", requestService.selectableMeasures());
        model.addAttribute("beneficiaryTypes", BeneficiaryType.values());
        return FORM_VIEW;
    }
}
