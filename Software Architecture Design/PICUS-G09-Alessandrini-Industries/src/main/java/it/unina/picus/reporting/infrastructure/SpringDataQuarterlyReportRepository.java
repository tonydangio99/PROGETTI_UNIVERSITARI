package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.ReportStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SpringDataQuarterlyReportRepository extends JpaRepository<QuarterlyReportEntity, UUID> {
    Optional<QuarterlyReportEntity> findByIdAndOperatorId(UUID id, UUID operatorId);

    Optional<QuarterlyReportEntity> findByOperatorIdAndPeriodYearAndPeriodQuarter(UUID operatorId, int year, int quarter);

    List<QuarterlyReportEntity> findByOperatorIdOrderByPeriodYearDescPeriodQuarterDesc(UUID operatorId);

    @Query("""
            SELECT new it.unina.picus.reporting.infrastructure.SpringDataQuarterlyReportRepository$HeaderRow(
                e.id, e.operatorId, e.periodYear, e.periodQuarter, e.status, e.submittedAt, e.households, e.beneficiaries,
                e.rejectionReason
            )
            FROM QuarterlyReportEntity e
            WHERE e.status <> :draftStatus
              AND (:periodYear IS NULL OR (e.periodYear = :periodYear AND e.periodQuarter = :periodQuarter))
              AND (:operatorId IS NULL OR e.operatorId = :operatorId)
            ORDER BY e.periodYear DESC, e.periodQuarter DESC, e.submittedAt DESC
            """)
    List<HeaderRow> findSubmittedHeaders(@Param("draftStatus") ReportStatus draftStatus,
                                         @Param("periodYear") Integer periodYear,
                                         @Param("periodQuarter") Integer periodQuarter,
                                         @Param("operatorId") UUID operatorId);

    record HeaderRow(
            UUID id,
            UUID operatorId,
            int periodYear,
            int periodQuarter,
            ReportStatus status,
            Instant submittedAt,
            Integer households,
            Integer beneficiaries,
            String rejectionReason
    ) {}
}
