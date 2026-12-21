package it.unina.picus.organizations.domain;

import java.util.List;
import java.util.Optional;

/**
 * Read/seed repository for reference municipalities used in territorial filtering (ADR-019).
 */
public interface MunicipalityRepository {

    /** Returns all municipalities ordered alphabetically by name. */
    List<Municipality> findAll();

    Optional<Municipality> findByIstatCode(String istatCode);

    long count();

    void saveAll(List<Municipality> municipalities);
}
