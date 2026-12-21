package it.unina.picus.reporting.web;

import it.unina.picus.reporting.application.BancoReportingService;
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

/**
 * Banco endpoints for consulting, filtering, approving and rejecting quarterly reports
 * (US#91, US#116, US#98, ADR-028).
 */
@Controller
@RequestMapping("/banco/rendicontazione")
@PreAuthorize("hasRole('BANCO')")
class BancoReportingController {

    private static final String STALE_REPORT_MESSAGE = "La scheda è stata modificata nel frattempo: ricarica la pagina";

    private final BancoReportingService service;

    BancoReportingController(BancoReportingService service) {
        this.service = service;
    }

    @GetMapping
    String list(@RequestParam(name = "periodo", required = false) String periodo,
                @RequestParam(name = "operatorId", required = false) String operatorId,
                Model model) {
        model.addAttribute("reports", service.listSubmitted(periodo, operatorId));
        model.addAttribute("periods", service.availablePeriods());
        model.addAttribute("operators", service.availableOperators());
        model.addAttribute("selectedPeriodo", periodo == null ? "" : periodo);
        model.addAttribute("selectedOperatorId", operatorId == null ? "" : operatorId);
        return "reporting/banco-list";
    }

    @GetMapping("/schede/{id}")
    String detail(@PathVariable String id, Model model) {
        model.addAttribute("detail", service.getDetail(id));
        if (!model.containsAttribute("rejectForm")) {
            model.addAttribute("rejectForm", new RejectReportForm());
        }
        return "reporting/banco-detail";
    }

    @PostMapping("/schede/{id}/approva")
    String approve(@PathVariable String id, RedirectAttributes redirect) {
        try {
            service.approve(id);
            redirect.addFlashAttribute("successMessage", "Scheda trimestrale approvata definitivamente");
        } catch (ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute("errorMessage", STALE_REPORT_MESSAGE);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        redirect.addAttribute("id", id);
        return "redirect:/banco/rendicontazione/schede/{id}";
    }

    @PostMapping("/schede/{id}/rifiuta")
    String reject(@PathVariable String id,
                  @Valid @ModelAttribute("rejectForm") RejectReportForm form,
                  BindingResult errors,
                  Model model,
                  RedirectAttributes redirect) {
        if (errors.hasErrors()) {
            model.addAttribute("detail", service.getDetail(id));
            return "reporting/banco-detail";
        }
        try {
            service.reject(id, form.getReason());
            redirect.addFlashAttribute("successMessage",
                    "Scheda rifiutata: l'Operatore potrà visualizzare la motivazione e reinviarla");
        } catch (ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute("errorMessage", STALE_REPORT_MESSAGE);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        redirect.addAttribute("id", id);
        return "redirect:/banco/rendicontazione/schede/{id}";
    }
}
