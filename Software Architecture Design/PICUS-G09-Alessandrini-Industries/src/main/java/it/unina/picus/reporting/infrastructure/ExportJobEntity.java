package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.ExportFormat;
import it.unina.picus.reporting.domain.ExportStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/**
 * Tabella {@code report_export_jobs} per tracciare lo stato degli export asincroni (ADR-030).
 */
@Entity
@Table(name = "report_export_jobs")
class ExportJobEntity {

    @Id
    private UUID id;

    @Column(name = "requested_by", nullable = false)
    private UUID requestedBy;

    @Column(name = "period_year", nullable = false)
    private int periodYear;

    @Column(name = "period_quarter", nullable = false)
    private int periodQuarter;

    @Column(name = "operator_id")
    private UUID operatorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ExportFormat format;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExportStatus status;

    @Column(name = "file_id")
    private UUID fileId;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Version
    private Long version;

    protected ExportJobEntity() {
    }

    UUID getId() { return id; }
    void setId(UUID id) { this.id = id; }
    UUID getRequestedBy() { return requestedBy; }
    void setRequestedBy(UUID requestedBy) { this.requestedBy = requestedBy; }
    int getPeriodYear() { return periodYear; }
    void setPeriodYear(int periodYear) { this.periodYear = periodYear; }
    int getPeriodQuarter() { return periodQuarter; }
    void setPeriodQuarter(int periodQuarter) { this.periodQuarter = periodQuarter; }
    UUID getOperatorId() { return operatorId; }
    void setOperatorId(UUID operatorId) { this.operatorId = operatorId; }
    ExportFormat getFormat() { return format; }
    void setFormat(ExportFormat format) { this.format = format; }
    ExportStatus getStatus() { return status; }
    void setStatus(ExportStatus status) { this.status = status; }
    UUID getFileId() { return fileId; }
    void setFileId(UUID fileId) { this.fileId = fileId; }
    String getErrorMessage() { return errorMessage; }
    void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    Instant getCreatedAt() { return createdAt; }
    void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    Instant getCompletedAt() { return completedAt; }
    void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    Long getVersion() { return version; }
    void setVersion(Long version) { this.version = version; }
}
