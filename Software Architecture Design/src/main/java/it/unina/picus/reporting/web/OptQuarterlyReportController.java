package it.unina.picus.reporting.web;

import it.unina.picus.reporting.application.OptQuarterlyReportService;
import it.unina.picus.reporting.application.OptReportDetailView;
import it.unina.picus.reporting.application.ReportingPeriodClosedException;
import it.unina.picus.reporting.domain.FieldProblem;
import it.unina.picus.reporting.domain.InvalidReportException;
import it.unina.picus.reporting.domain.OptAgeCounts;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * US#143: the OPT compiles its quarterly aggregate report (ADR-034), only for the OPT role.
 * One page holds the counts of every declared measure: within the 7-day OPT window
 * (ADR-034) it can be saved and sent to the Banco any number of times; after the window it
 * is read-only. A receipt page confirms the (last) submission.
 */
@Controller
@RequestMapping("/opt/report-trimestrali")
@PreAuthorize("hasRole('OPT')")
class OptQuarterlyReportController {

    private final OptQuarterlyReportService service;

    OptQuarterlyReportController(OptQuarterlyReportService service) {
        this.service = service;
    }

    @GetMapping
    String list(Model model) {
        model.addAttribute("reports", service.myReports());
        model.addAttribute("periodsToStart", service.periodsToStart());
        return "reporting/opt-list";
    }

    @PostMapping("/nuova")
    String create(@RequestParam("periodo") String period, RedirectAttributes redirect) {
        try {
            return "redirect:/opt/report-trimestrali/" + service.createDraft(period);
        } catch (ReportingPeriodClosedException | IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/opt/report-trimestrali";
        }
    }

    @GetMapping("/{id}")
    String form(@PathVariable String id, Model model) {
        OptReportDetailView report = service.get(id);
        OptReportForm form = OptReportForm.from(report);
        BindingResult errors = new BeanPropertyBindingResult(form, "form");
        addProblems(errors, report.problems());
        fillModel(model, report, form, errors);
        return "reporting/opt-form";
    }

    @PostMapping("/{id}/salva-bozza")
    String saveDraft(@PathVariable String id, @ModelAttribute("form") OptReportForm form,
                     BindingResult errors, Model model) {
        Map<UUID, Integer> counts = form.toCounts(errors);
        Map<UUID, OptAgeCounts> ages = form.toAgeCounts(errors);
        if (!errors.hasErrors()) {
            try {
                OptReportDetailView saved = service.saveDraft(id, counts, ages);
                return "redirect:/opt/report-trimestrali/" + saved.id();
            } catch (ReportingPeriodClosedException e) {
                return "redirect:/opt/report-trimestrali/" + id;
            }
        }
        fillModel(model, service.get(id), form, errors);
        return "reporting/opt-form";
    }

    @PostMapping("/{id}/invia")
    String submit(@PathVariable String id, @ModelAttribute("form") OptReportForm form,
                  BindingResult errors,
                  @RequestParam(name = "conferma", defaultValue = "false") boolean confirmed,
                  Model model, RedirectAttributes redirect) {
        Map<UUID, Integer> counts = form.toCounts(errors);
        Map<UUID, OptAgeCounts> ages = form.toAgeCounts(errors);
        if (errors.hasErrors()) {
            fillModel(model, service.get(id), form, errors);
            return "reporting/opt-form";
        }
        try {
            // The typed counts become the draft first, then the submission validates them:
            // on failure the OPT comes back to the same page with its values still there.
            service.saveDraft(id, counts, ages);
            if (!confirmed) {
                // Same rule as the Operatore's summary page: without the explicit confirmation
                // checkbox the report is not sent (counts stay saved in the draft).
                redirect.addFlashAttribute("errorMessage",
                        "Conferma che i dati sono corretti prima di inviare il report");
                return "redirect:/opt/report-trimestrali/" + id;
            }
            OptReportDetailView sent = service.submit(id);
            redirect.addFlashAttribute("successMessage", "Report inviato con successo al Banco Alimentare");
            return "redirect:/opt/report-trimestrali/" + sent.id() + "/ricevuta";
        } catch (InvalidReportException e) {
            OptReportDetailView report = service.get(id);
            addProblems(errors, e.getProblems());
            model.addAttribute("errorMessage", "Il report non è stato inviato: correggi i campi indicati");
            fillModel(model, report, OptReportForm.from(report), errors);
            return "reporting/opt-form";
        } catch (ReportingPeriodClosedException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/opt/report-trimestrali/" + id;
        }
    }

    @GetMapping("/{id}/ricevuta")
    String receipt(@PathVariable String id, Model model) {
        OptReportDetailView report = service.get(id);
        if (report.submittedAt() == null) {
            return "redirect:/opt/report-trimestrali/" + report.id();
        }
        model.addAttribute("report", report);
        return "reporting/opt-receipt";
    }

    private void fillModel(Model model, OptReportDetailView report, OptReportForm form, BindingResult errors) {
        model.addAttribute("report", report);
        model.addAttribute("form", form);
        model.addAttribute(BindingResult.MODEL_KEY_PREFIX + "form", errors);
    }

    /** Domain problems next to their fields, unless the field already has a binding error. */
    private static void addProblems(BindingResult errors, List<FieldProblem> problems) {
        if (problems == null) {
            return;
        }
        for (FieldProblem p : problems) {
            if (!errors.hasFieldErrors(p.field())) {
                errors.rejectValue(p.field(), "report." + p.field(), p.message());
            }
        }
    }
}
