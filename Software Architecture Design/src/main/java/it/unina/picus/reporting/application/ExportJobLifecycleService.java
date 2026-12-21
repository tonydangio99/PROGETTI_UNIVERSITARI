package it.unina.picus.reporting.application;

import it.unina.picus.files.api.FileStorageService;
import it.unina.picus.reporting.domain.ExportFormat;
import it.unina.picus.reporting.domain.ExportJob;
import it.unina.picus.reporting.domain.ExportJobRepository;
import it.unina.picus.reporting.domain.ExportReportRepository;
import it.unina.picus.reporting.domain.ExportStatus;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Confini transazionali brevi e separati per il ciclo di vita di {@link ExportJob}
 * (lettura a blocchi {@code readOnly}, aggiornamento di stato e pulizia file, ADR-030).
 */
@Service
public class ExportJobLifecycleService {

    private static final Logger log = LoggerFactory.getLogger(ExportJobLifecycleService.class);

    private final ExportJobRepository exportJobs;
    private final ExportReportRepository exportReports;
    private final FileStorageService fileStorage;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Autowired
    public ExportJobLifecycleService(ExportJobRepository exportJobs,
                                     ExportReportRepository exportReports,
                                     FileStorageService fileStorage,
                                     ApplicationEventPublisher eventPublisher) {
        this(exportJobs, exportReports, fileStorage, eventPublisher, Clock.system(ZoneId.of("Europe/Rome")));
    }

    ExportJobLifecycleService(ExportJobRepository exportJobs,
                              ExportReportRepository exportReports,
                              FileStorageService fileStorage,
                              ApplicationEventPublisher eventPublisher,
                              Clock clock) {
        this.exportJobs = exportJobs;
        this.exportReports = exportReports;
        this.fileStorage = fileStorage;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional
    public UUID createExportJob(UUID requestedBy, ReportingPeriod period, ExportFormat format) {
        return createExportJob(requestedBy, period, null, format);
    }

    @Transactional
    public UUID createExportJob(UUID requestedBy, ReportingPeriod period, UUID operatorId, ExportFormat format) {
        long count = exportReports.countApprovedForPeriodAndOperator(period, operatorId);
        if (count == 0) {
            throw new NoExportDataException(operatorId != null
                    ? "Nessuna scheda approvata disponibile per l'operatore e il trimestre selezionati"
                    : "Nessuna scheda approvata disponibile per il trimestre selezionato");
        }
        ExportJob job = ExportJob.start(requestedBy, period, operatorId, format, clock.instant());
        ExportJob saved = exportJobs.save(job);
        eventPublisher.publishEvent(new ExportJobRequestedEvent(saved.getId()));
        return saved.getId();
    }

    @Transactional(readOnly = true)
    public Optional<ExportJob> findJob(UUID jobId) {
        return exportJobs.findById(jobId);
    }

    @Transactional(readOnly = true)
    public ExportReportRepository.ExportReportPage readApprovedPage(ReportingPeriod period, int pageNumber, int pageSize) {
        return readApprovedPage(period, null, pageNumber, pageSize);
    }

    @Transactional(readOnly = true)
    public ExportReportRepository.ExportReportPage readApprovedPage(ReportingPeriod period,
                                                                   UUID operatorId,
                                                                   int pageNumber,
                                                                   int pageSize) {
        return exportReports.findApprovedPage(period, operatorId, pageNumber, pageSize);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markReady(UUID jobId, UUID fileId) {
        exportJobs.findById(jobId).ifPresent(job -> {
            if (job.getStatus() == ExportStatus.IN_CORSO) {
                job.markReady(fileId, clock.instant());
                exportJobs.save(job);
            }
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(UUID jobId, String reason) {
        exportJobs.findById(jobId).ifPresent(job -> {
            if (job.getStatus() != ExportStatus.PRONTO) {
                job.markFailed(reason, clock.instant());
                exportJobs.save(job);
            }
        });
    }

    @Transactional
    public int markInterruptedJobsAsFailed() {
        List<ExportJob> interrupted = exportJobs.findByStatus(ExportStatus.IN_CORSO);
        Instant now = clock.instant();
        for (ExportJob job : interrupted) {
            job.markFailed("Esportazione interrotta dal riavvio del server", now);
            exportJobs.save(job);
        }
        return interrupted.size();
    }

    @Transactional
    public int cleanupExpiredFiles(Duration retention) {
        Instant cutoff = clock.instant().minus(retention);
        List<ExportJob> expired = exportJobs.findExpiredWithFile(cutoff);
        int deleted = 0;
        for (ExportJob job : expired) {
            UUID fileId = job.getFileId();
            if (fileId != null) {
                try {
                    fileStorage.delete(fileId);
                } catch (Exception ex) {
                    log.warn("Impossibile eliminare il file scaduto fileId={} per exportJob={}: {}",
                            fileId, job.getId(), ex.getMessage());
                }
                job.clearExpiredFile();
                exportJobs.save(job);
                deleted++;
            }
        }
        return deleted;
    }
}
