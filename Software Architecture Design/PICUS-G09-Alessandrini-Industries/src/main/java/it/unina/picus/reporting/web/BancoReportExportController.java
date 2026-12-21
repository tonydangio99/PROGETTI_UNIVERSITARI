package it.unina.picus.reporting.web;

import it.unina.picus.reporting.application.ExportDownload;
import it.unina.picus.reporting.application.ExportQueueFullException;
import it.unina.picus.reporting.application.NoExportDataException;
import it.unina.picus.reporting.application.ReportExportService;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Endpoint web per l'esportazione asincrona della rendicontazione lato Banco
 * (US#40, QS#31, ADR-028, ADR-030, ADR-031).
 */
@Controller
@RequestMapping("/banco/rendicontazione/export")
@PreAuthorize("hasRole('BANCO')")
class BancoReportExportController {

    private final ReportExportService exportService;

    BancoReportExportController(ReportExportService exportService) {
        this.exportService = exportService;
    }

    @PostMapping
    String startExport(@RequestParam(name = "periodo", required = false) String periodo,
                       @RequestParam(name = "operatore", required = false) String operatore,
                       @RequestParam(name = "formato", defaultValue = "CSV") String formato,
                       RedirectAttributes redirect) {
        try {
            UUID jobId = exportService.requestExport(periodo, operatore, formato);
            redirect.addAttribute("jobId", jobId);
            return "redirect:/banco/rendicontazione/export/{jobId}";
        } catch (NoExportDataException ex) {
            redirect.addFlashAttribute("exportWarning", ex.getMessage());
            return "redirect:/banco/rendicontazione";
        } catch (ExportQueueFullException | IllegalArgumentException ex) {
            redirect.addFlashAttribute("exportError", ex.getMessage());
            return "redirect:/banco/rendicontazione";
        }
    }

    @GetMapping("/{jobId}")
    String jobStatus(@PathVariable String jobId, Model model) {
        model.addAttribute("job", exportService.getJob(jobId));
        return "reporting/export-status";
    }

    @GetMapping("/{jobId}/download")
    ResponseEntity<InputStreamResource> download(@PathVariable String jobId) {
        ExportDownload download = exportService.openDownload(jobId);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.filename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(download.contentType()))
                .contentLength(download.sizeBytes())
                .body(new InputStreamResource(download.content()));
    }
}
