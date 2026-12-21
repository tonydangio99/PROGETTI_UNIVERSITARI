package it.unina.picus.reporting.application;

import it.unina.picus.reporting.domain.ReportStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/** One row of the Operatore's report list (/schede). Contains no personal data. */
public record ReportSummaryView(
        UUID id,
        String periodCode,
        String periodShortLabel,
        String periodLabel,
        ReportStatus status,
        String statusLabel,
        LocalDateTime updatedAt,
        LocalDateTime submittedAt,
        String receiptNumber,
        String rejectionReason
) {}
