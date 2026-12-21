package it.unina.picus.reporting.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Non-sensitive projection of a submitted/reviewed quarterly report for the Banco list (US#91, ADR-028).
 * Encrypted personal and hourly-cost columns are deliberately omitted so list queries never decrypt them (QS#33).
 */
public record SubmittedReportHeader(
        UUID id,
        UUID operatorId,
        ReportingPeriod period,
        ReportStatus status,
        Instant submittedAt,
        Integer households,
        Integer beneficiaries,
        String rejectionReason
) {}
