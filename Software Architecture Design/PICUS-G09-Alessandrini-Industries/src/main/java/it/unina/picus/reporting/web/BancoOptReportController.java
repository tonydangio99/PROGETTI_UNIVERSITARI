package it.unina.picus.reporting.web;

import it.unina.picus.reporting.application.BancoOptReportService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * US#146: the Banco consults the OPT quarterly reports (ADR-034) — list filtered by
 * quarter and OPT, per-measure totals, submission completeness and single-report detail.
 * Printing is done by the pages themselves (like the OPT receipt): their "Stampa" button
 * calls {@code window.print()}, so the browser preview opens directly from the page being
 * shown and nothing is downloaded or stored server-side.
 */
@Controller
@RequestMapping("/banco/report-trimestrali")
@PreAuthorize("hasRole('BANCO')")
class BancoOptReportController {

    private final BancoOptReportService service;

    BancoOptReportController(BancoOptReportService service) {
        this.service = service;
    }

    @GetMapping
    String list(@RequestParam(name = "periodo", required = false) String periodo,
                @RequestParam(name = "optId", required = false) String optId,
                Model model) {
        model.addAttribute("result", service.listReports(periodo, optId));
        return "reporting/banco-opt-list";
    }

    @GetMapping("/{id}")
    String detail(@PathVariable String id, Model model) {
        model.addAttribute("detail", service.getDetail(id));
        return "reporting/banco-opt-detail";
    }
}
