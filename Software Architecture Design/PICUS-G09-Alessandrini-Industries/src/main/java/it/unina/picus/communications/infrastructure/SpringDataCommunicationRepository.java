package it.unina.picus.communications.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface SpringDataCommunicationRepository extends JpaRepository<CommunicationEntity, UUID> {
    List<CommunicationEntity> findAllByOrderBySentAtDesc();
}
