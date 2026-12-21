package it.unina.picus.reporting.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence of the OPT quarterly reports (ADR-034). */
public interface OptQuarterlyReportRepository {

    OptQuarterlyReport save(OptQuarterlyReport report);

    Optional<OptQuarterlyReport> findById(UUID id);

    /** Ownership-filtered lookup: a report of another OPT looks like a missing one (ADR-012). */
    Optional<OptQuarterlyReport> findByIdAndOptId(UUID id, UUID optId);

    boolean existsById(UUID id);

    Optional<OptQuarterlyReport> findByOptIdAndPeriod(UUID optId, ReportingPeriod period);

    /** All reports of one OPT, most recent period first. */
    List<OptQuarterlyReport> findByOptId(UUID optId);

    /** All reports (drafts included) of a period; callers filter by status. */
    List<OptQuarterlyReport> findByPeriod(ReportingPeriod period);

    /** All submitted reports, most recent submission first. */
    List<OptQuarterlyReport> findAllSubmitted();
}
