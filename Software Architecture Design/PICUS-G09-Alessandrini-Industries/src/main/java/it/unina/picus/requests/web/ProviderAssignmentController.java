package it.unina.picus.requests.web;

import it.unina.picus.requests.application.RequestService;
import it.unina.picus.requests.domain.AppointmentModality;
import it.unina.picus.requests.domain.AssignmentStatus;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Controller lato erogatore (OPT o Operatore) per accettazione (US#21), rifiuto (US#68),
 * rinuncia (US#90) ed esito a fine erogazione (US#92) degli incarichi assegnati dal Banco
 * (ADR-017, ADR-021, ADR-032).
 */
@Controller
@RequestMapping("/incarichi")
@PreAuthorize("hasAnyRole('OPT', 'OPERATORE')")
public class ProviderAssignmentController {

    static final String LIST_VIEW = "requests/assignments";
    static final String CONCURRENCY_ERROR_MESSAGE = "La richiesta è stata modificata nel frattempo: ricarica la pagina";
    static final String ACCEPTED_MESSAGE = "Incarico accettato e appuntamento confermato";
    static final String DECLINED_MESSAGE = "Incarico rifiutato";
    static final String RENOUNCED_MESSAGE = "Hai rinunciato all'incarico: lo slot è di nuovo libero e il Banco potrà riassegnare la richiesta";
    static final String OUTCOME_MESSAGE = "Esito registrato: la richiesta è completata";
    static final String MISSING_OUTCOME_REASON_MESSAGE = "La motivazione è obbligatoria se la misura non è stata erogata";

    private final RequestService requestService;

    public ProviderAssignmentController(RequestService requestService) {
        this.requestService = requestService;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("assignments", requestService.getAssignmentsForCurrentProvider());
        model.addAttribute("modalities", AppointmentModality.values());
        if (!model.containsAttribute("acceptForm")) {
            model.addAttribute("acceptForm", new AcceptAssignmentForm());
        }
        if (!model.containsAttribute("renounceForm")) {
            model.addAttribute("renounceForm", new RenounceAssignmentForm());
        }
        if (!model.containsAttribute("declineForm")) {
            model.addAttribute("declineForm", new DeclineAssignmentForm());
        }
        addOutcomeAttributes(model);
        return LIST_VIEW;
    }

    /**
     * L'id è letto come String così un id malformato produce lo stesso 404 di un id inesistente (ADR-012, ADR-021).
     */
    @PostMapping("/{id}/accetta")
    public String accept(@PathVariable String id,
                         @Valid @ModelAttribute("acceptForm") AcceptAssignmentForm form,
                         BindingResult errors,
                         Model model,
                         RedirectAttributes redirect) {
        // Verifica prima la proprietà: un tentativo su incarico altrui o inesistente deve sempre dare 404 (QS#28).
        requestService.assertAssignmentAccessible(id);

        validateAppointmentFields(form, errors);
        if (errors.hasErrors()) {
            model.addAttribute("assignments", requestService.getAssignmentsForCurrentProvider());
            model.addAttribute("modalities", AppointmentModality.values());
            model.addAttribute("openAcceptId", id);
            model.addAttribute("renounceForm", new RenounceAssignmentForm());
            model.addAttribute("declineForm", new DeclineAssignmentForm());
            addOutcomeAttributes(model);
            return LIST_VIEW;
        }

        try {
            requestService.acceptAssignment(
                    id,
                    form.getSlotId().toString(),
                    form.getModality(),
                    form.getLocation(),
                    form.getContactPerson(),
                    form.getVideoCallLink()
            );
            redirect.addFlashAttribute("successMessage", ACCEPTED_MESSAGE);
        } catch (ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute("errorMessage", CONCURRENCY_ERROR_MESSAGE);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/incarichi";
    }

    /**
     * US#68: rifiuto motivato di un incarico proposto. La motivazione è obbligatoria e resta
     * visibile al Banco nello storico della richiesta. La proprietà si verifica prima della
     * validazione, così un incarico altrui dà sempre 404 (QS#28).
     */
    @PostMapping("/{id}/rifiuta")
    public String decline(@PathVariable String id,
                          @Valid @ModelAttribute("declineForm") DeclineAssignmentForm form,
                          BindingResult errors,
                          Model model,
                          RedirectAttributes redirect) {
        requestService.assertAssignmentAccessible(id);

        if (errors.hasErrors()) {
            model.addAttribute("assignments", requestService.getAssignmentsForCurrentProvider());
            model.addAttribute("modalities", AppointmentModality.values());
            model.addAttribute("acceptForm", new AcceptAssignmentForm());
            model.addAttribute("renounceForm", new RenounceAssignmentForm());
            model.addAttribute("openDeclineId", id);
            addOutcomeAttributes(model);
            return LIST_VIEW;
        }

        try {
            requestService.declineAssignment(id, form.getReason());
            redirect.addFlashAttribute("successMessage", DECLINED_MESSAGE);
        } catch (ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute("errorMessage", CONCURRENCY_ERROR_MESSAGE);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/incarichi";
    }

    /**
     * US#90, ADR-032: rinuncia motivata a un incarico accettato, prima dell'inizio dell'appuntamento.
     * La proprietà si verifica prima della validazione, così un incarico altrui dà sempre 404 (QS#28).
     */
    @PostMapping("/{id}/rinuncia")
    public String renounce(@PathVariable String id,
                           @Valid @ModelAttribute("renounceForm") RenounceAssignmentForm form,
                           BindingResult errors,
                           Model model,
                           RedirectAttributes redirect) {
        requestService.assertAssignmentAccessible(id);

        if (errors.hasErrors()) {
            model.addAttribute("assignments", requestService.getAssignmentsForCurrentProvider());
            model.addAttribute("modalities", AppointmentModality.values());
            model.addAttribute("acceptForm", new AcceptAssignmentForm());
            model.addAttribute("declineForm", new DeclineAssignmentForm());
            model.addAttribute("openRenounceId", id);
            addOutcomeAttributes(model);
            return LIST_VIEW;
        }

        try {
            requestService.renounceAssignment(id, form.getReason());
            redirect.addFlashAttribute("successMessage", RENOUNCED_MESSAGE);
        } catch (ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute("errorMessage", CONCURRENCY_ERROR_MESSAGE);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/incarichi";
    }

    /**
     * US#92, ADR-032: esito dell'incarico accettato, solo dopo la fine dell'appuntamento.
     * La proprietà si verifica prima della validazione, così un incarico altrui dà sempre 404 (QS#28).
     */
    @PostMapping("/{id}/esito")
    public String recordOutcome(@PathVariable String id,
                                @Valid @ModelAttribute("outcomeForm") RecordOutcomeForm form,
                                BindingResult errors,
                                Model model,
                                RedirectAttributes redirect) {
        requestService.assertAssignmentAccessible(id);

        if (form.getOutcome() == AssignmentStatus.NON_EROGATA
                && (form.getReason() == null || form.getReason().isBlank())) {
            errors.rejectValue("reason", "required", MISSING_OUTCOME_REASON_MESSAGE);
        }
        if (errors.hasErrors()) {
            model.addAttribute("assignments", requestService.getAssignmentsForCurrentProvider());
            model.addAttribute("modalities", AppointmentModality.values());
            model.addAttribute("acceptForm", new AcceptAssignmentForm());
            model.addAttribute("renounceForm", new RenounceAssignmentForm());
            model.addAttribute("declineForm", new DeclineAssignmentForm());
            model.addAttribute("openOutcomeId", id);
            addOutcomeAttributes(model);
            return LIST_VIEW;
        }

        try {
            requestService.recordOutcome(id, form.getOutcome(), form.getReason(), form.getSuggestedMeasureId());
            redirect.addFlashAttribute("successMessage", OUTCOME_MESSAGE);
        } catch (ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute("errorMessage", CONCURRENCY_ERROR_MESSAGE);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/incarichi";
    }

    /** US#92: form dell'esito e misure attive del catalogo da suggerire come passo successivo. */
    private void addOutcomeAttributes(Model model) {
        if (!model.containsAttribute("outcomeForm")) {
            model.addAttribute("outcomeForm", new RecordOutcomeForm());
        }
        model.addAttribute("catalogMeasures", requestService.selectableMeasures());
    }

    private static void validateAppointmentFields(AcceptAssignmentForm form, BindingResult errors) {
        if (form.getModality() == AppointmentModality.PRESENZA) {
            if (form.getLocation() == null || form.getLocation().isBlank()) {
                errors.rejectValue("location", "required", "Il luogo è obbligatorio per gli appuntamenti in presenza");
            }
            if (form.getContactPerson() == null || form.getContactPerson().isBlank()) {
                errors.rejectValue("contactPerson", "required", "Il referente è obbligatorio per gli appuntamenti in presenza");
            }
        } else if (form.getModality() == AppointmentModality.DISTANZA) {
            if (form.getVideoCallLink() == null || form.getVideoCallLink().isBlank()) {
                errors.rejectValue("videoCallLink", "required", "Il collegamento alla videochiamata è obbligatorio per gli appuntamenti a distanza");
            }
        }
    }
}
