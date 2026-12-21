package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.ExportStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

interface SpringDataExportJobRepository extends JpaRepository<ExportJobEntity, UUID> {

    List<ExportJobEntity> findByStatus(ExportStatus status);

    @Query("""
            SELECT e FROM ExportJobEntity e
            WHERE e.fileId IS NOT NULL
              AND COALESCE(e.completedAt, e.createdAt) < :cutoff
            """)
    List<ExportJobEntity> findExpiredWithFile(@Param("cutoff") Instant cutoff);
}
