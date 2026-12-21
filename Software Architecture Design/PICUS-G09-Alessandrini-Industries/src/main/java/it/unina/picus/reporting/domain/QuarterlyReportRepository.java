package it.unina.picus.reporting.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuarterlyReportRepository {
    /** Inserts or updates; fails on a stale version (optimistic locking, ADR-025). */
    QuarterlyReport save(QuarterlyReport report);

    /** Loads a report by id for the Banco administrative review (US#98, ADR-028). */
    Optional<QuarterlyReport> findById(UUID id);

    /** Ownership check in the query itself (ADR-012, ADR-028). */
    Optional<QuarterlyReport> findByIdAndOperatorId(UUID id, UUID operatorId);

    /** Only tells whether the id exists, without loading the report (ADR-012). */
    boolean existsById(UUID id);

    Optional<QuarterlyReport> findByOperatorIdAndPeriod(UUID operatorId, ReportingPeriod period);

    /** The Operatore's reports, most recent period first. */
    List<QuarterlyReport> findByOperatorId(UUID operatorId);

    /**
     * Non-encrypted headers of all non-draft reports for the Banco list (US#91, ADR-028),
     * optionally filtered by period and/or operator, most recent period and submission first.
     */
    List<SubmittedReportHeader> findSubmittedHeaders(ReportingPeriod period, UUID operatorId);
}
