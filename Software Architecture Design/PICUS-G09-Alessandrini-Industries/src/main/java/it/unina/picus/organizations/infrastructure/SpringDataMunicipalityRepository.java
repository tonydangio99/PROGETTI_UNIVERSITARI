package it.unina.picus.organizations.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataMunicipalityRepository extends JpaRepository<MunicipalityEntity, String> {
    List<MunicipalityEntity> findAllByOrderByNameAsc();
}
