package it.unina.picus.reporting.application;

import java.time.LocalDateTime;
import java.util.UUID;

/** One row of the Banco's list of submitted OPT reports (/banco/report-trimestrali, US#146). */
public record BancoOptReportSummaryView(
        UUID id,
        UUID optId,
        String optName,
        String periodCode,
        String periodShortLabel,
        String periodLabel,
        LocalDateTime submittedAt,
        int totalBeneficiaries
) {}
