package it.unina.picus.reporting.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExportJobRepository {

    ExportJob save(ExportJob job);

    Optional<ExportJob> findById(UUID id);

    List<ExportJob> findByStatus(ExportStatus status);

    List<ExportJob> findExpiredWithFile(Instant cutoff);
}
