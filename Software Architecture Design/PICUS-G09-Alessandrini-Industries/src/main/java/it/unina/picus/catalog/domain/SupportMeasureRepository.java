package it.unina.picus.catalog.domain;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface SupportMeasureRepository {
    Optional<SupportMeasure> findById(SupportMeasureId id);
    List<SupportMeasure> findByIds(Set<SupportMeasureId> ids);
    List<SupportMeasure> findAllActive();
    void save(SupportMeasure measure);
}