package it.unina.picus.catalog.application;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.catalog.domain.SupportMeasure;
import it.unina.picus.catalog.domain.SupportMeasureId;
import it.unina.picus.catalog.domain.SupportMeasureRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class CatalogService implements CatalogQueryService {

    private final SupportMeasureRepository measureRepository;

    public CatalogService(SupportMeasureRepository measureRepository) {
        this.measureRepository = measureRepository;
    }

    @Transactional
    public UUID addMeasure(String name, String category, String description) {
        SupportMeasureId id = SupportMeasureId.newId();
        SupportMeasure measure = new SupportMeasure(id, name, category, description, true);
        measureRepository.save(measure);
        return id.value();
    }

    @Transactional
    public void updateMeasure(UUID measureId, String name, String category, String description) {
        SupportMeasure measure = measureRepository.findById(new SupportMeasureId(measureId))
                .orElseThrow(() -> new IllegalArgumentException("Misura non trovata: " + measureId));
        measure.update(name, category, description);
        measureRepository.save(measure);
    }

    @Transactional
    public void deactivateMeasure(UUID measureId) {
        SupportMeasure measure = measureRepository.findById(new SupportMeasureId(measureId))
                .orElseThrow(() -> new IllegalArgumentException("Misura non trovata: " + measureId));
        measure.deactivate();
        measureRepository.save(measure);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MeasureDto> findActiveMeasures() {
        return measureRepository.findAllActive().stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MeasureDto> findById(UUID measureId) {
        if (measureId == null) {
            return Optional.empty();
        }
        return measureRepository.findById(new SupportMeasureId(measureId))
                .map(this::toDto);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MeasureDto> findByIds(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<SupportMeasureId> domainIds = ids.stream()
                .map(SupportMeasureId::new)
                .collect(Collectors.toSet());
        return measureRepository.findByIds(domainIds).stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActive(UUID measureId) {
        if (measureId == null) {
            return false;
        }
        return measureRepository.findById(new SupportMeasureId(measureId))
                .map(SupportMeasure::isActive)
                .orElse(false);
    }

    private MeasureDto toDto(SupportMeasure m) {
        return new MeasureDto(
                m.getId().value(),
                m.getName(),
                m.getCategory(),
                m.getDescription(),
                m.isActive()
        );
    }
}