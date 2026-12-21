package it.unina.picus.reporting.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Job periodico che rimuove i file di export scaduti (dopo 24 ore) tramite {@code files.api} (ADR-030).
 */
@Component
public class ReportExportCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(ReportExportCleanupJob.class);

    private final ExportJobLifecycleService lifecycle;
    private final Duration retention;

    public ReportExportCleanupJob(ExportJobLifecycleService lifecycle,
                                  @Value("${picus.reporting.export.retention-hours:24}") long retentionHours) {
        this.lifecycle = lifecycle;
        this.retention = Duration.ofHours(retentionHours);
    }

    @Scheduled(fixedDelayString = "${picus.reporting.export.cleanup-interval-ms:86400000}")
    public void purgeExpiredExports() {
        int removed = lifecycle.cleanupExpiredFiles(retention);
        if (removed > 0) {
            log.info("Pulizia export scaduti completata: rimossi {} file", removed);
        }
    }
}
