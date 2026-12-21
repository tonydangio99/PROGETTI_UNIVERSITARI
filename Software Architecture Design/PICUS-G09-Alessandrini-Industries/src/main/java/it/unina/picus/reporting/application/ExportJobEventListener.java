package it.unina.picus.reporting.application;

import it.unina.picus.audit.api.AuditAction;
import it.unina.picus.audit.api.AuditEvent;
import it.unina.picus.audit.api.AuditLog;
import it.unina.picus.audit.api.AuditOutcome;
import it.unina.picus.reporting.domain.ExportJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Avvia il worker asincrono solo dopo il commit della transazione di creazione di {@link ExportJob}
 * (ADR-030, {@code AFTER_COMMIT}). Se la coda è satura ({@link TaskRejectedException}), marca il job
 * come {@code FALLITO}, registra l'evento di audit e propaga {@link ExportQueueFullException}.
 */
@Component
public class ExportJobEventListener {

    private static final Logger log = LoggerFactory.getLogger(ExportJobEventListener.class);
    static final String QUEUE_FULL_MESSAGE = "Troppe esportazioni in corso, riprova tra qualche minuto";
    private static final ThreadLocal<ExportQueueFullException> REJECTION = new ThreadLocal<>();

    private final ReportExportWorker worker;
    private final ExportJobLifecycleService lifecycle;
    private final AuditLog auditLog;

    public ExportJobEventListener(ReportExportWorker worker,
                                  ExportJobLifecycleService lifecycle,
                                  AuditLog auditLog) {
        this.worker = worker;
        this.lifecycle = lifecycle;
        this.auditLog = auditLog;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onExportJobRequested(ExportJobRequestedEvent event) {
        try {
            worker.processJob(event.jobId());
        } catch (TaskRejectedException ex) {
            log.warn("Coda export piena, richiesta rifiutata: jobId={}", event.jobId());
            lifecycle.markFailed(event.jobId(), QUEUE_FULL_MESSAGE);
            lifecycle.findJob(event.jobId()).ifPresent(job ->
                    auditLog.record(AuditEvent.of(
                            job.getRequestedBy(),
                            AuditAction.REPORT_EXPORTED,
                            "EXPORT_JOB",
                            job.getId(),
                            AuditOutcome.FAILURE
                    ))
            );
            REJECTION.set(new ExportQueueFullException(QUEUE_FULL_MESSAGE, ex));
        }
    }

    static ExportQueueFullException takeRejection() {
        ExportQueueFullException ex = REJECTION.get();
        REJECTION.remove();
        return ex;
    }

    static void clearRejection() {
        REJECTION.remove();
    }
}
