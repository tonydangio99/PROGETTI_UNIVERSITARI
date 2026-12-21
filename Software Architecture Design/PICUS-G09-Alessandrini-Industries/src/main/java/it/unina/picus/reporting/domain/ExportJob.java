package it.unina.picus.reporting.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Job persistito per l'esportazione asincrona della rendicontazione (ADR-030).
 */
public class ExportJob {

    private static final int MAX_ERROR_LENGTH = 500;

    private final UUID id;
    private final UUID requestedBy;
    private final ReportingPeriod period;
    private final UUID operatorId;
    private final ExportFormat format;
    private ExportStatus status;
    private UUID fileId;
    private String errorMessage;
    private final Instant createdAt;
    private Instant completedAt;
    private final Long version;

    public ExportJob(UUID id,
                     UUID requestedBy,
                     ReportingPeriod period,
                     ExportFormat format,
                     ExportStatus status,
                     UUID fileId,
                     String errorMessage,
                     Instant createdAt,
                     Instant completedAt,
                     Long version) {
        this(id, requestedBy, period, null, format, status, fileId, errorMessage, createdAt, completedAt, version);
    }

    public ExportJob(UUID id,
                     UUID requestedBy,
                     ReportingPeriod period,
                     UUID operatorId,
                     ExportFormat format,
                     ExportStatus status,
                     UUID fileId,
                     String errorMessage,
                     Instant createdAt,
                     Instant completedAt,
                     Long version) {
        this.id = Objects.requireNonNull(id);
        this.requestedBy = Objects.requireNonNull(requestedBy);
        this.period = Objects.requireNonNull(period);
        this.operatorId = operatorId;
        this.format = Objects.requireNonNull(format);
        this.status = Objects.requireNonNull(status);
        this.fileId = fileId;
        this.errorMessage = errorMessage;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.completedAt = completedAt;
        this.version = version;
    }

    public static ExportJob start(UUID requestedBy,
                                  ReportingPeriod period,
                                  ExportFormat format,
                                  Instant now) {
        return start(requestedBy, period, null, format, now);
    }

    public static ExportJob start(UUID requestedBy,
                                  ReportingPeriod period,
                                  UUID operatorId,
                                  ExportFormat format,
                                  Instant now) {
        return new ExportJob(
                UUID.randomUUID(),
                requestedBy,
                period,
                operatorId,
                format,
                ExportStatus.IN_CORSO,
                null,
                null,
                now,
                null,
                null
        );
    }

    public void markReady(UUID storedFileId, Instant now) {
        if (status != ExportStatus.IN_CORSO) {
            throw new IllegalStateException("Solo un job in corso può diventare pronto");
        }
        this.fileId = Objects.requireNonNull(storedFileId, "fileId obbligatorio");
        this.errorMessage = null;
        this.status = ExportStatus.PRONTO;
        this.completedAt = Objects.requireNonNull(now);
    }

    public void markFailed(String reason, Instant now) {
        if (status == ExportStatus.PRONTO) {
            throw new IllegalStateException("Un job già pronto non può passare a fallito");
        }
        this.status = ExportStatus.FALLITO;
        this.fileId = null;
        this.errorMessage = truncateError(reason);
        this.completedAt = Objects.requireNonNull(now);
    }

    public void clearExpiredFile() {
        this.fileId = null;
    }

    private static String truncateError(String reason) {
        if (reason == null || reason.isBlank()) {
            return "Errore durante la generazione del file di esportazione";
        }
        String trimmed = reason.trim();
        return trimmed.length() <= MAX_ERROR_LENGTH ? trimmed : trimmed.substring(0, MAX_ERROR_LENGTH);
    }

    public UUID getId() { return id; }
    public UUID getRequestedBy() { return requestedBy; }
    public ReportingPeriod getPeriod() { return period; }
    public UUID getOperatorId() { return operatorId; }
    public ExportFormat getFormat() { return format; }
    public ExportStatus getStatus() { return status; }
    public UUID getFileId() { return fileId; }
    public String getErrorMessage() { return errorMessage; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Long getVersion() { return version; }
}
