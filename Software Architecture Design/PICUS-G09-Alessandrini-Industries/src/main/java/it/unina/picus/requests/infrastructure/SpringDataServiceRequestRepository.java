package it.unina.picus.requests.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SpringDataServiceRequestRepository extends JpaRepository<ServiceRequestEntity, UUID> {

    Optional<ServiceRequestEntity> findByIdAndRequesterId(UUID id, UUID requesterId);

    @Query("select distinct r from ServiceRequestEntity r join r.assignments a " +
           "where a.id = :assignmentId and a.providerId = :providerId")
    Optional<ServiceRequestEntity> findByAssignmentIdAndProviderId(@Param("assignmentId") UUID assignmentId,
                                                                   @Param("providerId") UUID providerId);

    List<ServiceRequestEntity> findAllByOrderByCreatedAtDesc();

    List<ServiceRequestEntity> findByRequesterIdOrderByCreatedAtDesc(UUID requesterId);

    @Query("select distinct r from ServiceRequestEntity r join r.assignments a " +
           "where a.providerId = :providerId order by r.createdAt desc")
    List<ServiceRequestEntity> findByProviderIdOrderByCreatedAtDesc(@Param("providerId") UUID providerId);

    @Query("select count(r) from ServiceRequestEntity r " +
           "where r.requesterId = :requesterId and r.lastStatusChangeAt > r.requesterSeenAt")
    long countUnseenByRequesterId(@Param("requesterId") UUID requesterId);

    @Query("select count(r) from ServiceRequestEntity r " +
           "where r.status = it.unina.picus.requests.domain.RequestStatus.IN_ATTESA " +
           "and not exists (select a from AssignmentEntity a where a.request = r " +
           "and a.status in (it.unina.picus.requests.domain.AssignmentStatus.PROPOSTO, " +
           "it.unina.picus.requests.domain.AssignmentStatus.ACCETTATO))")
    long countPendingWithoutActiveAssignment();

    @Query("select distinct r from ServiceRequestEntity r join r.assignments a " +
           "where r.status = it.unina.picus.requests.domain.RequestStatus.IN_ATTESA " +
           "and a.status = it.unina.picus.requests.domain.AssignmentStatus.PROPOSTO " +
           "and a.proposedAt <= :cutoff")
    List<ServiceRequestEntity> findWithExpiredProposedAssignments(@Param("cutoff") Instant cutoff);
}
