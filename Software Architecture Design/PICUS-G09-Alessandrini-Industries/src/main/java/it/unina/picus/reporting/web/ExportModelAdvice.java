package it.unina.picus.reporting.web;

import it.unina.picus.reporting.application.ExportOperatorOptionView;
import it.unina.picus.reporting.application.ExportPeriodOptionView;
import it.unina.picus.reporting.application.ReportExportService;
import it.unina.picus.reporting.domain.ExportFormat;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.List;

/**
 * Popola le opzioni di esportazione per la vista rendicontazione del Banco senza modificare
 * {@link BancoReportingController} (evita conflitti di merge su branch paralleli).
 */
@ControllerAdvice(assignableTypes = {BancoReportingController.class, BancoReportExportController.class})
class ExportModelAdvice {

    private final ObjectProvider<ReportExportService> exportServiceProvider;

    ExportModelAdvice(ObjectProvider<ReportExportService> exportServiceProvider) {
        this.exportServiceProvider = exportServiceProvider;
    }

    @ModelAttribute("exportOperators")
    List<ExportOperatorOptionView> exportOperators() {
        ReportExportService exportService = exportServiceProvider.getIfAvailable();
        return exportService == null ? List.of() : exportService.availableExportOperators();
    }

    @ModelAttribute("exportPeriods")
    List<ExportPeriodOptionView> exportPeriods() {
        ReportExportService exportService = exportServiceProvider.getIfAvailable();
        return exportService == null ? List.of() : exportService.availableExportPeriods();
    }

    @ModelAttribute("exportFormats")
    ExportFormat[] exportFormats() {
        return ExportFormat.values();
    }
}
