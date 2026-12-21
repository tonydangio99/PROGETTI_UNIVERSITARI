package it.unina.picus.catalog.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

interface SpringDataSupportMeasureRepository extends JpaRepository<SupportMeasureEntity, UUID> {
    List<SupportMeasureEntity> findByActiveTrueOrderByNameAsc();
}