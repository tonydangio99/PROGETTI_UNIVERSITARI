package it.unina.picus.reporting.domain;

import java.util.List;
import java.util.UUID;

/**
 * Lettura paginata delle sole schede {@code APPROVATA} per l'export asincrono (ADR-030).
 */
public interface ExportReportRepository {

    default long countApprovedForPeriod(ReportingPeriod period) {
        return countApprovedForPeriodAndOperator(period, null);
    }

    long countApprovedForPeriodAndOperator(ReportingPeriod period, UUID operatorId);

    default ExportReportPage findApprovedPage(ReportingPeriod period, int pageNumber, int pageSize) {
        return findApprovedPage(period, null, pageNumber, pageSize);
    }

    ExportReportPage findApprovedPage(ReportingPeriod period, UUID operatorId, int pageNumber, int pageSize);

    List<ReportingPeriod> findDistinctApprovedPeriods();

    List<UUID> findDistinctApprovedOperatorIds();

    record ExportReportPage(List<ExportReportRow> rows, boolean hasNext) {
    }
}
