package it.unina.picus.reporting.application;

import it.unina.picus.audit.api.AuditAction;
import it.unina.picus.audit.api.AuditEvent;
import it.unina.picus.audit.api.AuditLog;
import it.unina.picus.audit.api.AuditOutcome;
import it.unina.picus.files.api.FilePolicy;
import it.unina.picus.files.api.FileStorageService;
import it.unina.picus.files.api.StoredFileDto;
import it.unina.picus.reporting.domain.ExportJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

/**
 * Worker asincrono su executor dedicato {@code exportExecutor} (ADR-030).
 * Separa lettura paginata {@code readOnly}, scrittura su {@link FileStorageService},
 * aggiornamento stato di {@link ExportJob} e audit {@code REPORT_EXPORTED}.
 */
@Component
public class ReportExportWorker {

    static final int CHUNK_SIZE = 100;
    private static final Logger log = LoggerFactory.getLogger(ReportExportWorker.class);

    private final ExportJobLifecycleService lifecycle;
    private final FileStorageService fileStorage;
    private final AuditLog auditLog;

    public ReportExportWorker(ExportJobLifecycleService lifecycle,
                              FileStorageService fileStorage,
                              AuditLog auditLog) {
        this.lifecycle = lifecycle;
        this.fileStorage = fileStorage;
        this.auditLog = auditLog;
    }

    @Async("exportExecutor")
    public void processJob(UUID jobId) {
        Optional<ExportJob> loaded = lifecycle.findJob(jobId);
        if (loaded.isEmpty()) {
            log.warn("Job di export non trovato: jobId={}", jobId);
            return;
        }
        ExportJob job = loaded.get();
        if (!job.getStatus().isRunning()) {
            return;
        }

        Path tempFile = null;
        UUID storedFileId = null;
        try {
            tempFile = Files.createTempFile("picus-export-", job.getFormat().getExtension());
            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(tempFile))) {
                ReportExportFormatter.write(
                        job.getFormat(),
                        job.getPeriod(),
                        page -> lifecycle.readApprovedPage(job.getPeriod(), job.getOperatorId(), page, CHUNK_SIZE),
                        out
                );
            }

            try (InputStream in = Files.newInputStream(tempFile)) {
                StoredFileDto stored = fileStorage.store(
                        job.getFormat().filenameFor(job.getPeriod()),
                        job.getFormat().getContentType(),
                        in,
                        FilePolicy.EXPORT
                );
                storedFileId = stored.id();
            }

            lifecycle.markReady(jobId, storedFileId);
            auditLog.record(AuditEvent.of(
                    job.getRequestedBy(),
                    AuditAction.REPORT_EXPORTED,
                    "EXPORT_JOB",
                    jobId,
                    AuditOutcome.SUCCESS
            ));
            log.info("Export completato: jobId={} periodo={} formato={} fileId={}",
                    jobId, job.getPeriod().code(), job.getFormat(), storedFileId);
        } catch (Exception ex) {
            log.error("Export fallito: jobId={} periodo={} formato={}",
                    jobId, job.getPeriod().code(), job.getFormat(), ex);
            if (storedFileId != null) {
                try {
                    fileStorage.delete(storedFileId);
                } catch (Exception cleanupEx) {
                    log.warn("Pulizia file fallita dopo errore export fileId={}: {}", storedFileId, cleanupEx.getMessage());
                }
            }
            lifecycle.markFailed(jobId, ex.getMessage());
            auditLog.record(AuditEvent.of(
                    job.getRequestedBy(),
                    AuditAction.REPORT_EXPORTED,
                    "EXPORT_JOB",
                    jobId,
                    AuditOutcome.FAILURE
            ));
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                    // Best-effort temp cleanup
                }
            }
        }
    }
}
