package it.unina.picus.catalog.infrastructure;

import it.unina.picus.catalog.domain.SupportMeasure;
import it.unina.picus.catalog.domain.SupportMeasureId;
import it.unina.picus.catalog.domain.SupportMeasureRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public class JpaSupportMeasureRepository implements SupportMeasureRepository {

    private final SpringDataSupportMeasureRepository springDataRepo;

    public JpaSupportMeasureRepository(SpringDataSupportMeasureRepository springDataRepo) {
        this.springDataRepo = springDataRepo;
    }

    @Override
    public Optional<SupportMeasure> findById(SupportMeasureId id) {
        return springDataRepo.findById(id.value()).map(this::toDomain);
    }

    @Override
    public List<SupportMeasure> findByIds(Set<SupportMeasureId> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<UUID> rawIds = ids.stream().map(SupportMeasureId::value).toList();
        return springDataRepo.findAllById(rawIds).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<SupportMeasure> findAllActive() {
        return springDataRepo.findByActiveTrueOrderByNameAsc().stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public void save(SupportMeasure measure) {
        SupportMeasureEntity entity = new SupportMeasureEntity(
                measure.getId().value(),
                measure.getName(),
                measure.getCategory(),
                measure.getDescription(),
                measure.isActive()
        );
        springDataRepo.save(entity);
    }

    private SupportMeasure toDomain(SupportMeasureEntity e) {
        return new SupportMeasure(
                new SupportMeasureId(e.getId()),
                e.getName(),
                e.getCategory(),
                e.getDescription(),
                e.isActive()
        );
    }
}