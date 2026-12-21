package it.unina.picus.organizations.infrastructure;

import it.unina.picus.organizations.domain.Municipality;
import it.unina.picus.organizations.domain.MunicipalityRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class JpaMunicipalityRepository implements MunicipalityRepository {

    private final SpringDataMunicipalityRepository springRepo;

    public JpaMunicipalityRepository(SpringDataMunicipalityRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public List<Municipality> findAll() {
        return springRepo.findAllByOrderByNameAsc().stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<Municipality> findByIstatCode(String istatCode) {
        if (istatCode == null || istatCode.isBlank()) {
            return Optional.empty();
        }
        return springRepo.findById(istatCode.trim()).map(this::toDomain);
    }

    @Override
    public long count() {
        return springRepo.count();
    }

    @Override
    public void saveAll(List<Municipality> municipalities) {
        if (municipalities == null || municipalities.isEmpty()) {
            return;
        }
        List<MunicipalityEntity> entities = municipalities.stream()
                .map(m -> new MunicipalityEntity(m.istatCode(), m.name(), m.latitude(), m.longitude()))
                .toList();
        springRepo.saveAll(entities);
    }

    private Municipality toDomain(MunicipalityEntity e) {
        return new Municipality(e.getIstatCode(), e.getName(), e.getLatitude(), e.getLongitude());
    }
}
