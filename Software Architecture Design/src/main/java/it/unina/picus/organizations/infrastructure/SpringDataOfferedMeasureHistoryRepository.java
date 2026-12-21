package it.unina.picus.organizations.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface SpringDataOfferedMeasureHistoryRepository extends JpaRepository<OfferedMeasureHistoryEntity, UUID> {
    List<OfferedMeasureHistoryEntity> findByRecipientId(UUID recipientId);
}
