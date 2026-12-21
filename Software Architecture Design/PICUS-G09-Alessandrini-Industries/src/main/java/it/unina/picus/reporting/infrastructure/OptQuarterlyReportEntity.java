package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.OptReportStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Row of {@code opt_quarterly_reports} (ADR-034). Only aggregate counts are stored: no
 * personal data, so no field encryption (ADR-027) applies here.
 */
@Entity
@Table(name = "opt_quarterly_reports",
        uniqueConstraints = @UniqueConstraint(name = "uk_opt_reports_opt_period",
                columnNames = {"opt_id", "period_year", "period_quarter"}))
class OptQuarterlyReportEntity {

    @Id
    private UUID id;

    @Column(name = "opt_id", nullable = false)
    private UUID optId;

    @Column(name = "period_year", nullable = false)
    private int periodYear;

    @Column(name = "period_quarter", nullable = false)
    private int periodQuarter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OptReportStatus status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "opt_quarterly_report_measures",
            joinColumns = @JoinColumn(name = "opt_report_id"))
    @OrderColumn(name = "position")
    private List<OptMeasureCountEmbeddable> measures = new ArrayList<>();

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private Instant submittedAt;

    @Column(length = 64)
    private String receiptNumber;

    @Version
    private Long version;

    protected OptQuarterlyReportEntity() {
    }

    // Package-private accessors used only by JpaOptQuarterlyReportRepository.
    UUID getId() { return id; }
    void setId(UUID id) { this.id = id; }
    UUID getOptId() { return optId; }
    void setOptId(UUID optId) { this.optId = optId; }
    int getPeriodYear() { return periodYear; }
    void setPeriodYear(int periodYear) { this.periodYear = periodYear; }
    int getPeriodQuarter() { return periodQuarter; }
    void setPeriodQuarter(int periodQuarter) { this.periodQuarter = periodQuarter; }
    OptReportStatus getStatus() { return status; }
    void setStatus(OptReportStatus status) { this.status = status; }
    List<OptMeasureCountEmbeddable> getMeasures() { return measures; }
    void setMeasures(List<OptMeasureCountEmbeddable> measures) { this.measures = measures; }
    Instant getCreatedAt() { return createdAt; }
    void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    Instant getUpdatedAt() { return updatedAt; }
    void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    Instant getSubmittedAt() { return submittedAt; }
    void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }
    String getReceiptNumber() { return receiptNumber; }
    void setReceiptNumber(String receiptNumber) { this.receiptNumber = receiptNumber; }
    Long getVersion() { return version; }
    void setVersion(Long version) { this.version = version; }
}
