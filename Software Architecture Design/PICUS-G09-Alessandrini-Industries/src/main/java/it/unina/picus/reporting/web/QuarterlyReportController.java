package it.unina.picus.reporting.web;

import it.unina.picus.reporting.application.NotFoundException;
import it.unina.picus.reporting.application.QuarterlyReportService;
import it.unina.picus.reporting.application.ReportDetailView;
import it.unina.picus.reporting.application.ReportingPeriodClosedException;
import it.unina.picus.reporting.domain.ContractType;
import it.unina.picus.reporting.domain.FieldProblem;
import it.unina.picus.reporting.domain.InvalidReportException;
import it.unina.picus.reporting.domain.OperatorLevel;
import it.unina.picus.reporting.domain.OperatorType;
import it.unina.picus.reporting.domain.ReportNotEditableException;
import it.unina.picus.reporting.domain.ReportStatus;
import it.unina.picus.reporting.domain.ReportingPeriod;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.Set;

/**
 * US#37: guided compilation of the quarterly report (ADR-026), only for the Operatore (ADR-028).
 * <p>
 * All sections are stacked on one page, each block a normal form with "Indietro" and "Continua"
 * posting to its own section route, so it works without JavaScript: the redirect to the next
 * section reveals its block below the previous ones. With htmx, every change of a field posts
 * the section after 500 ms and "Continua" posts it on submit: the server saves the draft and
 * returns only that block with the errors next to the fields ({@code HX-Request} header), and
 * the page script reveals the next block below it.
 */
@Controller
@RequestMapping("/schede")
@PreAuthorize("hasRole('OPERATORE')")
class QuarterlyReportController {

    static final int SECTIONS = 5;
    private static final List<String> SECTION_TITLES = List.of(
            "Dati anagrafici", "Tipologia e contratto", "Impegno e costo", "Destinatari aggregati", "Rete dei servizi");
    private static final Set<String> COMPUTED_FIELDS = Set.of("genderTotal", "ageTotal");

    private final QuarterlyReportService service;

    QuarterlyReportController(QuarterlyReportService service) {
        this.service = service;
    }

    @ModelAttribute
    void common(Model model) {
        model.addAttribute("sectionTitles", SECTION_TITLES);
    }

    @GetMapping
    String list(@RequestParam(name = "anno", required = false) String rawAnno,
                @RequestParam(name = "trimestre", required = false) String trimestre,
                @RequestParam(name = "stato", required = false) String stato,
                Model model) {
        Integer anno = parseYear(rawAnno);
        Integer quarter = parseQuarter(trimestre);
        ReportStatus status = parseStatus(stato);
        boolean hasFilters = anno != null || quarter != null || status != null;

        model.addAttribute("reports", service.myReports(anno, quarter, status));
        model.addAttribute("periodsToStart", service.periodsToStart());
        model.addAttribute("availableYears", service.availableYears());
        model.addAttribute("statuses", ReportStatus.values());
        model.addAttribute("selectedAnno", anno);
        model.addAttribute("selectedTrimestre", quarter != null ? "T" + quarter : "");
        model.addAttribute("selectedStato", status != null ? status.name() : "");
        model.addAttribute("hasFilters", hasFilters);
        model.addAttribute("historyQuery", historyQuery(anno, quarter, status));
        return "reporting/list";
    }

    /** The active history filters as a query string ("" when none), built only from already-parsed values. */
    private static String historyQuery(Integer anno, Integer quarter, ReportStatus status) {
        UriComponentsBuilder query = UriComponentsBuilder.newInstance();
        if (anno != null) {
            query.queryParam("anno", anno);
        }
        if (quarter != null) {
            query.queryParam("trimestre", "T" + quarter);
        }
        if (status != null) {
            query.queryParam("stato", status.name());
        }
        return query.build().toUriString();
    }

    /** An invalid year is ignored like an invalid quarter or status, instead of a 400 error page. */
    private static Integer parseYear(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            int year = Integer.parseInt(raw.trim());
            return year > 0 ? year : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer parseQuarter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toUpperCase();
        if (normalized.startsWith("T") || normalized.startsWith("Q")) {
            normalized = normalized.substring(1);
        }
        try {
            int q = Integer.parseInt(normalized);
            return (q >= 1 && q <= 4) ? q : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static ReportStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim();
        for (ReportStatus s : ReportStatus.values()) {
            if (s.name().equalsIgnoreCase(normalized) || s.getLabel().equalsIgnoreCase(normalized)) {
                return s;
            }
        }
        return null;
    }

    @PostMapping("/nuova")
    String create(@RequestParam("periodo") String period, RedirectAttributes redirect) {
        try {
            return "redirect:/schede/" + service.createDraft(period) + "/sezioni/1";
        } catch (ReportingPeriodClosedException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/schede";
        }
    }

    @GetMapping("/{id}/sezioni/{n}")
    String section(@PathVariable String id, @PathVariable int n, Model model) {
        checkSection(n);
        ReportDetailView report = service.get(id);
        if (!report.editable()) {
            return "redirect:/schede/" + report.id() + "/ricevuta";
        }
        ReportForm form = ReportForm.from(report);
        BindingResult errors = new BeanPropertyBindingResult(form, "form");
        addProblems(errors, report.problems(), n);
        model.addAttribute("form", form);
        model.addAttribute(BindingResult.MODEL_KEY_PREFIX + "form", errors);
        fillSectionModel(model, report, n);
        return "reporting/section";
    }

    @PostMapping("/{id}/sezioni/{n}")
    String saveSection(@PathVariable String id, @PathVariable int n,
                       @ModelAttribute("form") ReportForm form, BindingResult errors,
                       @RequestParam(name = "nav", required = false) String nav,
                       @RequestHeader(name = "HX-Request", required = false) String htmx,
                       Model model, HttpServletResponse response) {
        checkSection(n);
        ReportDetailView report;
        try {
            report = switch (n) {
                case 1 -> service.savePersonalData(id, form.personalData());
                case 2 -> service.saveEmployment(id, form.employment());
                case 3 -> service.saveEffort(id, form.effort());
                case 4 -> service.saveBeneficiaries(id, form.beneficiaryCounts());
                default -> service.saveServiceNetwork(id, form.serviceNetwork());
            };
        } catch (ReportNotEditableException e) {
            // Already sent, for example from another device: show the receipt.
            if (htmx != null) {
                // htmx loads this page in full instead of swapping it into the section.
                response.setHeader("HX-Redirect", "/schede/" + id + "/ricevuta");
                return "reporting/fields :: redirected";
            }
            return "redirect:/schede/" + id + "/ricevuta";
        }

        // "Continua" (nav=next, or a plain submit without the button) may advance to the
        // next section only once every field of this section is compiled and valid
        // (report.sectionComplete, the rules of ADR-025). Draft autosave via htmx has no
        // nav parameter and never advances or reports the still-missing fields.
        boolean advancing = "next".equals(nav) || (nav == null && htmx == null);

        if (htmx != null || errors.hasErrors()) {
            // Same section again: the values just typed, the totals computed by the server and
            // the errors. Only this section was posted, so the other stacked sections are
            // filled with their saved values without touching the posted form's binding result.
            // Whoever tried to continue also sees what is still missing in this section;
            // the block carries data-section-complete so the page script does not reveal
            // the next section (see reporting/section.html).
            form.copySavedSectionsFrom(ReportForm.from(report), n);
            form.refreshTotals(report);
            addProblems(errors, advancing ? report.missingOrWrong() : report.problems(), n);
            fillSectionModel(model, report, n);
            return htmx != null ? "reporting/section-block :: sectionBlockForModel" : "reporting/section";
        }
        if (advancing && !report.sectionComplete(n)) {
            // Complete check without binding errors: stay, showing what is still missing.
            form.copySavedSectionsFrom(ReportForm.from(report), n);
            form.refreshTotals(report);
            addProblems(errors, report.missingOrWrong(), n);
            fillSectionModel(model, report, n);
            return "reporting/section";
        }
        if ("prev".equals(nav)) {
            return n == 1 ? "redirect:/schede" : "redirect:/schede/" + report.id() + "/sezioni/" + (n - 1);
        }
        return n == SECTIONS
                ? "redirect:/schede/" + report.id() + "/riepilogo"
                : "redirect:/schede/" + report.id() + "/sezioni/" + (n + 1);
    }

    @GetMapping("/{id}/riepilogo")
    String summary(@PathVariable String id, Model model) {
        ReportDetailView report = service.get(id);
        if (!report.editable()) {
            return "redirect:/schede/" + report.id() + "/ricevuta";
        }
        model.addAttribute("report", report);
        model.addAttribute("submissionOpens",
                ReportingPeriod.parse(report.periodCode()).lastDay().plusDays(1));
        model.addAttribute("submissionDeadline", report.deadline());
        return "reporting/summary";
    }

    @PostMapping("/{id}/invia")
    String submit(@PathVariable String id,
                  @RequestParam(name = "conferma", defaultValue = "false") boolean confirmed,
                  RedirectAttributes redirect) {
        if (!confirmed) {
            // Still go through the service, so a report of someone else gives 404 and not this message.
            service.get(id);
            redirect.addFlashAttribute("errorMessage", "Conferma che i dati sono corretti prima di inviare la scheda");
            return "redirect:/schede/" + id + "/riepilogo";
        }
        try {
            ReportDetailView sent = service.submit(id);
            redirect.addFlashAttribute("successMessage", "Scheda inviata con successo al Banco Alimentare");
            return "redirect:/schede/" + sent.id() + "/ricevuta";
        } catch (InvalidReportException e) {
            redirect.addFlashAttribute("errorMessage", "La scheda non è stata inviata: correggi i campi indicati");
        } catch (ReportingPeriodClosedException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/schede/" + id + "/riepilogo";
    }

    @GetMapping("/{id}/ricevuta")
    String receipt(@PathVariable String id,
                   @RequestParam(name = "anno", required = false) String anno,
                   @RequestParam(name = "trimestre", required = false) String trimestre,
                   @RequestParam(name = "stato", required = false) String stato,
                   Model model) {
        ReportDetailView report = service.get(id);
        if (report.submittedAt() == null) {
            return "redirect:/schede/" + report.id() + "/riepilogo";
        }
        model.addAttribute("report", report);
        // US#118 AC3: "Torna alle schede" keeps the filters the Operatore came from.
        model.addAttribute("backToList",
                "/schede" + historyQuery(parseYear(anno), parseQuarter(trimestre), parseStatus(stato)));
        return "reporting/receipt";
    }

    private static void checkSection(int n) {
        if (n < 1 || n > SECTIONS) {
            throw new NotFoundException("Sezione non trovata");
        }
    }

    private static void fillSectionModel(Model model, ReportDetailView report, int n) {
        model.addAttribute("report", report);
        model.addAttribute("section", n);
        model.addAttribute("operatorTypes", OperatorType.values());
        model.addAttribute("contractTypes", ContractType.values());
        model.addAttribute("levels", OperatorLevel.values());
    }

    /** Domain problems of this section next to their fields, unless the field already has a binding error. */
    private static void addProblems(BindingResult errors, List<FieldProblem> problems, int section) {
        for (FieldProblem p : problems) {
            if (p.section() != section) {
                continue;
            }
            if (COMPUTED_FIELDS.contains(p.field()) || !errors.hasFieldErrors(p.field())) {
                errors.rejectValue(p.field(), "report." + p.field(), p.message());
            }
        }
    }
}
