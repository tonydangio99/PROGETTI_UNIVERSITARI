package it.unina.picus.reporting.application;

import it.unina.picus.reporting.domain.ReportStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Row of the Banco report list (/banco/rendicontazione, US#91, ADR-028).
 * Contains no encrypted personal or salary fields (ADR-027, QS#33).
 */
public record BancoReportSummaryView(
        UUID id,
        UUID operatorId,
        String operatorName,
        String periodCode,
        String periodShortLabel,
        String periodLabel,
        ReportStatus status,
        String statusLabel,
        LocalDateTime submittedAt,
        Integer households,
        Integer beneficiaries,
        String rejectionReason
) {}
