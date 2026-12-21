package it.unina.picus.reporting.application;

import it.unina.picus.reporting.domain.OptReportStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * One row of the OPT's own report list (/opt/report-trimestrali). {@code totalBeneficiaries}
 * is null while at least one measure has no count yet (draft only). {@code editable} is true
 * while the quarter's window is still open (ADR-034): past the deadline the row can only be
 * viewed, no longer compiled or updated.
 */
public record OptReportSummaryView(
        UUID id,
        String periodCode,
        String periodShortLabel,
        String periodLabel,
        OptReportStatus status,
        String statusLabel,
        LocalDateTime updatedAt,
        LocalDateTime submittedAt,
        String receiptNumber,
        Integer totalBeneficiaries,
        boolean editable
) {}
