package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.ExportJob;
import it.unina.picus.reporting.domain.ExportJobRepository;
import it.unina.picus.reporting.domain.ExportStatus;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class JpaExportJobRepository implements ExportJobRepository {

    private final SpringDataExportJobRepository springData;

    JpaExportJobRepository(SpringDataExportJobRepository springData) {
        this.springData = springData;
    }

    @Override
    public ExportJob save(ExportJob job) {
        return toDomain(springData.saveAndFlush(toEntity(job)));
    }

    @Override
    public Optional<ExportJob> findById(UUID id) {
        return springData.findById(id).map(JpaExportJobRepository::toDomain);
    }

    @Override
    public List<ExportJob> findByStatus(ExportStatus status) {
        return springData.findByStatus(status).stream()
                .map(JpaExportJobRepository::toDomain)
                .toList();
    }

    @Override
    public List<ExportJob> findExpiredWithFile(Instant cutoff) {
        return springData.findExpiredWithFile(cutoff).stream()
                .map(JpaExportJobRepository::toDomain)
                .toList();
    }

    private static ExportJobEntity toEntity(ExportJob j) {
        ExportJobEntity e = new ExportJobEntity();
        e.setId(j.getId());
        e.setRequestedBy(j.getRequestedBy());
        e.setPeriodYear(j.getPeriod().year());
        e.setPeriodQuarter(j.getPeriod().quarter());
        e.setOperatorId(j.getOperatorId());
        e.setFormat(j.getFormat());
        e.setStatus(j.getStatus());
        e.setFileId(j.getFileId());
        e.setErrorMessage(j.getErrorMessage());
        e.setCreatedAt(j.getCreatedAt());
        e.setCompletedAt(j.getCompletedAt());
        e.setVersion(j.getVersion());
        return e;
    }

    private static ExportJob toDomain(ExportJobEntity e) {
        return new ExportJob(
                e.getId(),
                e.getRequestedBy(),
                new ReportingPeriod(e.getPeriodYear(), e.getPeriodQuarter()),
                e.getOperatorId(),
                e.getFormat(),
                e.getStatus(),
                e.getFileId(),
                e.getErrorMessage(),
                e.getCreatedAt(),
                e.getCompletedAt(),
                e.getVersion()
        );
    }
}
