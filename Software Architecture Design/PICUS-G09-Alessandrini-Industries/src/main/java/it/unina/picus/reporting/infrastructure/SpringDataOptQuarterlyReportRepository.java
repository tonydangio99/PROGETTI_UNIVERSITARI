package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.OptReportStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SpringDataOptQuarterlyReportRepository extends JpaRepository<OptQuarterlyReportEntity, UUID> {

    Optional<OptQuarterlyReportEntity> findByIdAndOptId(UUID id, UUID optId);

    Optional<OptQuarterlyReportEntity> findByOptIdAndPeriodYearAndPeriodQuarter(
            UUID optId, int periodYear, int periodQuarter);

    List<OptQuarterlyReportEntity> findByOptIdOrderByPeriodYearDescPeriodQuarterDesc(UUID optId);

    List<OptQuarterlyReportEntity> findByPeriodYearAndPeriodQuarter(int periodYear, int periodQuarter);

    List<OptQuarterlyReportEntity> findByStatusOrderBySubmittedAtDesc(OptReportStatus status);
}
