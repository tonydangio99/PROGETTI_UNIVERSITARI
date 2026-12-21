package it.unina.picus.reporting.application;

import it.unina.picus.reporting.domain.OptMeasureCount;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Detail of one submitted OPT report for the Banco (US#146, ADR-034). Drafts are never shown. */
public record BancoOptReportDetailView(
        UUID id,
        UUID optId,
        String optName,
        String periodCode,
        String periodShortLabel,
        String periodLabel,
        LocalDateTime submittedAt,
        String receiptNumber,
        List<OptMeasureCount> lines,
        int totalBeneficiaries
) {}
