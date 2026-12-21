package it.unina.picus.requests.web;

import it.unina.picus.requests.application.RequestService;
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
 * Controller lato Banco per le richieste ricevute (US#35) (ADR-021).
 * Azioni sul dettaglio: rifiuto (US#39), annullamento (US#29) e assegnazione (US#38).
 */
@Controller
@RequestMapping("/banco/richieste")
@PreAuthorize("hasRole('BANCO')")
public class BancoRequestController {

    static final String LIST_VIEW = "requests/banco-list";
    static final String DETAIL_VIEW = "requests/banco-detail";
    static final String ASSIGN_SUCCESS_MESSAGE = "Richiesta proposta all'erogatore selezionato";
    static final String REJECT_SUCCESS_MESSAGE = "Richiesta rifiutata";
    static final String CANCEL_SUCCESS_MESSAGE = "Richiesta annullata";
    static final String CONCURRENCY_ERROR_MESSAGE = "La richiesta è stata modificata nel frattempo: ricarica la pagina";

    private final RequestService requestService;

    public BancoRequestController(RequestService requestService) {
        this.requestService = requestService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) UUID requesterId, Model model) {
        model.addAttribute("requests", requestService.getRequestsForBanco(requesterId));
        model.addAttribute("requesterId", requesterId);
        return LIST_VIEW;
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable String id, Model model) {
        populateDetail(id, model);
        if (!model.containsAttribute("rejectForm")) {
            model.addAttribute("rejectForm", new RejectRequestForm());
        }
        return DETAIL_VIEW;
    }

    /**
     * US#38: propone la richiesta all'erogatore scelto e torna al dettaglio.
     * {@code providerId} arriva come String: un valore mancante o malformato dà un messaggio d'errore, non un 400.
     */
    @PostMapping("/{id}/assegna")
    public String assign(@PathVariable String id,
                         @RequestParam(required = false) String providerId,
                         RedirectAttributes redirect) {
        try {
            requestService.assignToProvider(id, parseUuidOrNull(providerId));
            redirect.addFlashAttribute("successMessage", ASSIGN_SUCCESS_MESSAGE);
        } catch (ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute("errorMessage", CONCURRENCY_ERROR_MESSAGE);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        redirect.addAttribute("id", id);
        return "redirect:/banco/richieste/{id}";
    }

    /**
     * Rifiuta una richiesta in attesa con motivazione obbligatoria per conto del Banco (US#39, ADR-017, ADR-021).
     */
    @PostMapping("/{id}/rifiuta")
    public String reject(@PathVariable String id,
                         @Valid @ModelAttribute("rejectForm") RejectRequestForm form,
                         BindingResult errors,
                         Model model,
                         RedirectAttributes redirect) {
        if (errors.hasErrors()) {
            populateDetail(id, model);
            return DETAIL_VIEW;
        }

        try {
            requestService.rejectRequest(id, form.getReason());
            redirect.addFlashAttribute("successMessage", REJECT_SUCCESS_MESSAGE);
        } catch (ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute("errorMessage", CONCURRENCY_ERROR_MESSAGE);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        redirect.addAttribute("id", id);
        return "redirect:/banco/richieste/{id}";
    }

    /**
     * Annulla una richiesta prima dell'erogazione per conto del Banco Alimentare (US#29, ADR-017, ADR-020, ADR-021).
     */
    @PostMapping("/{id}/annulla")
    public String cancel(@PathVariable String id, RedirectAttributes redirect) {
        try {
            requestService.cancelAsBanco(id);
            redirect.addFlashAttribute("successMessage", CANCEL_SUCCESS_MESSAGE);
        } catch (ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute("errorMessage", CONCURRENCY_ERROR_MESSAGE);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        redirect.addAttribute("id", id);
        return "redirect:/banco/richieste/{id}";
    }

    /** Dati comuni alla vista di dettaglio, anche quando il rifiuto torna con errori di validazione. */
    private void populateDetail(String id, Model model) {
        model.addAttribute("request", requestService.getRequestDetailForBanco(id));
        model.addAttribute("assignableProviders", requestService.getAssignableProvidersForBanco(id));
        model.addAttribute("requesterLocation", requestService.getRequesterLocationForBanco(id).orElse(null));
    }

    private static UUID parseUuidOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException notAUuid) {
            return null;
        }
    }
}
