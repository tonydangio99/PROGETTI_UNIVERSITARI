package it.unina.picus.reporting.application;

import java.util.List;

/**
 * Everything the Banco list page (/banco/report-trimestrali, US#146) needs in one model:
 * the filtered submitted reports, the per-measure totals of the selected quarter, the
 * filter options and the submission completeness of that quarter.
 *
 * @param selectedPeriodCode code of the quarter actually shown (the requested one, or the
 *                           most recent submitted one when none was requested), "" when there are no reports
 * @param missingOpts active OPTs that have not submitted the selected quarter (named, so the
 *                    Banco can chase them), sorted by name
 */
public record BancoOptReportsView(
        List<BancoOptReportSummaryView> reports,
        List<OptMeasureTotalView> measureTotals,
        List<PeriodOptionView> periods,
        List<OptOptionView> opts,
        String selectedPeriodCode,
        String selectedPeriodLabel,
        String selectedOptId,
        String selectedOptName,
        int sentOptCount,
        int totalOptCount,
        int notSentOptCount,
        List<OptOptionView> missingOpts
) {}
