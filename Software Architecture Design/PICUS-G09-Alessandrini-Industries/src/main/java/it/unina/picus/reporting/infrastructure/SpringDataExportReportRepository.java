package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.ReportStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * Query di sola lettura su {@link QuarterlyReportEntity} per l'export asincrono (ADR-030).
 * Carica in modo paginato le schede nello stato richiesto (es. {@code APPROVATA}),
 * decifrando automaticamente i campi anagrafici tramite JPA {@code AttributeConverter}.
 */
interface SpringDataExportReportRepository extends Repository<QuarterlyReportEntity, UUID> {

    @Query("""
            SELECT COUNT(e)
            FROM QuarterlyReportEntity e
            WHERE e.status = :status
              AND e.periodYear = :periodYear
              AND e.periodQuarter = :periodQuarter
              AND (:operatorId IS NULL OR e.operatorId = :operatorId)
            """)
    long countApproved(@Param("status") ReportStatus status,
                       @Param("periodYear") int periodYear,
                       @Param("periodQuarter") int periodQuarter,
                       @Param("operatorId") UUID operatorId);

    @Query("""
            SELECT e
            FROM QuarterlyReportEntity e
            WHERE e.status = :status
              AND e.periodYear = :periodYear
              AND e.periodQuarter = :periodQuarter
              AND (:operatorId IS NULL OR e.operatorId = :operatorId)
            ORDER BY e.submittedAt ASC, e.id ASC
            """)
    Page<QuarterlyReportEntity> findApprovedPage(@Param("status") ReportStatus status,
                                                 @Param("periodYear") int periodYear,
                                                 @Param("periodQuarter") int periodQuarter,
                                                 @Param("operatorId") UUID operatorId,
                                                 Pageable pageable);

    @Query("""
            SELECT DISTINCT e.operatorId
            FROM QuarterlyReportEntity e
            WHERE e.status = :status
            """)
    List<UUID> findDistinctOperatorIdsByStatus(@Param("status") ReportStatus status);

    @Query("""
            SELECT DISTINCT new it.unina.picus.reporting.infrastructure.SpringDataExportReportRepository$PeriodKey(
                e.periodYear, e.periodQuarter
            )
            FROM QuarterlyReportEntity e
            WHERE e.status = :status
            ORDER BY e.periodYear DESC, e.periodQuarter DESC
            """)
    List<PeriodKey> findDistinctPeriodsByStatus(@Param("status") ReportStatus status);

    record PeriodKey(int year, int quarter) {
    }
}
