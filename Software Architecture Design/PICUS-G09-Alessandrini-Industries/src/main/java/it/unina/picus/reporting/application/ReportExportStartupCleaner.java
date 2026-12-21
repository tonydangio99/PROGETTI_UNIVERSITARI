package it.unina.picus.reporting.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * All'avvio marca come {@code FALLITO} eventuali job rimasti {@code IN_CORSO} a seguito di un riavvio/crash (ADR-030).
 */
@Component
public class ReportExportStartupCleaner {

    private static final Logger log = LoggerFactory.getLogger(ReportExportStartupCleaner.class);

    private final ExportJobLifecycleService lifecycle;

    public ReportExportStartupCleaner(ExportJobLifecycleService lifecycle) {
        this.lifecycle = lifecycle;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void failInterruptedJobs() {
        int updated = lifecycle.markInterruptedJobsAsFailed();
        if (updated > 0) {
            log.warn("Marcati {} job di esportazione interrotti come FALLITO all'avvio", updated);
        }
    }
}
