package it.unina.picus.catalog.api;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface CatalogQueryService {
    List<MeasureDto> findActiveMeasures();
    Optional<MeasureDto> findById(UUID measureId);
    List<MeasureDto> findByIds(Set<UUID> ids);
    boolean isActive(UUID measureId);
}