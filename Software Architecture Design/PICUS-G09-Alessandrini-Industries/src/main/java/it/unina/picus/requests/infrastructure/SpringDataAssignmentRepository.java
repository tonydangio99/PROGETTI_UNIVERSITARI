package it.unina.picus.requests.infrastructure;

import it.unina.picus.requests.domain.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface SpringDataAssignmentRepository extends JpaRepository<AssignmentEntity, UUID> {
    long countByProviderIdAndStatus(UUID providerId, AssignmentStatus status);
}
