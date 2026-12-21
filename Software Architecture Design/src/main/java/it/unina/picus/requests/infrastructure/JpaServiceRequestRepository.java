package it.unina.picus.requests.infrastructure;

import it.unina.picus.requests.domain.AppointmentDetails;
import it.unina.picus.requests.domain.Assignment;
import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.ServiceRequest;
import it.unina.picus.requests.domain.ServiceRequestRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class JpaServiceRequestRepository implements ServiceRequestRepository {

    private final SpringDataServiceRequestRepository springData;
    private final SpringDataAssignmentRepository springDataAssignments;

    JpaServiceRequestRepository(SpringDataServiceRequestRepository springData,
                                SpringDataAssignmentRepository springDataAssignments) {
        this.springData = springData;
        this.springDataAssignments = springDataAssignments;
    }

    @Override
    public void save(ServiceRequest request) {
        ServiceRequestEntity entity = new ServiceRequestEntity(
                request.getId(),
                request.getRequesterId(),
                request.getMeasureId(),
                request.getBeneficiaryType(),
                request.getHouseholdSize(),
                request.getDetails(),
                request.getStatus(),
                request.getRejectionReason(),
                request.getCreatedAt(),
                request.getLastStatusChangeAt(),
                request.getRequesterSeenAt(),
                request.getUpdatedAt(),
                request.getVersion()
        );
        for (Assignment assignment : request.getAssignments()) {
            AppointmentDetails appt = assignment.getAppointment();
            entity.addAssignment(new AssignmentEntity(
                    assignment.getId(),
                    assignment.getProviderId(),
                    assignment.getStatus(),
                    assignment.getProposedAt(),
                    assignment.getRespondedAt(),
                    appt != null ? appt.date() : null,
                    appt != null ? appt.startTime() : null,
                    appt != null ? appt.endTime() : null,
                    appt != null ? appt.modality() : null,
                    appt != null ? appt.location() : null,
                    appt != null ? appt.contactPerson() : null,
                    appt != null ? appt.videoCallLink() : null,
                    assignment.getProviderReason(),
                    assignment.getClosedAt(),
                    assignment.getSuggestedMeasureId()
            ));
        }
        springData.save(entity);
    }

    @Override
    public Optional<ServiceRequest> findById(UUID id) {
        return springData.findById(id).map(JpaServiceRequestRepository::toDomain);
    }

    @Override
    public Optional<ServiceRequest> findByIdAndRequesterId(UUID id, UUID requesterId) {
        return springData.findByIdAndRequesterId(id, requesterId).map(JpaServiceRequestRepository::toDomain);
    }

    @Override
    public Optional<ServiceRequest> findByAssignmentIdAndProviderId(UUID assignmentId, UUID providerId) {
        return springData.findByAssignmentIdAndProviderId(assignmentId, providerId)
                .map(JpaServiceRequestRepository::toDomain);
    }

    @Override
    public boolean existsById(UUID id) {
        return springData.existsById(id);
    }

    @Override
    public boolean existsAssignmentById(UUID assignmentId) {
        return springDataAssignments.existsById(assignmentId);
    }

    @Override
    public List<ServiceRequest> findAllOrderByCreatedAtDesc() {
        return springData.findAllByOrderByCreatedAtDesc().stream()
                .map(JpaServiceRequestRepository::toDomain)
                .toList();
    }

    @Override
    public List<ServiceRequest> findByRequesterIdOrderByCreatedAtDesc(UUID requesterId) {
        return springData.findByRequesterIdOrderByCreatedAtDesc(requesterId).stream()
                .map(JpaServiceRequestRepository::toDomain)
                .toList();
    }

    @Override
    public List<ServiceRequest> findByProviderIdOrderByCreatedAtDesc(UUID providerId) {
        return springData.findByProviderIdOrderByCreatedAtDesc(providerId).stream()
                .map(JpaServiceRequestRepository::toDomain)
                .toList();
    }

    @Override
    public long countUnseenByRequesterId(UUID requesterId) {
        return springData.countUnseenByRequesterId(requesterId);
    }

    @Override
    public long countPendingWithoutActiveAssignment() {
        return springData.countPendingWithoutActiveAssignment();
    }

    @Override
    public List<ServiceRequest> findWithExpiredProposedAssignments(Instant cutoff) {
        return springData.findWithExpiredProposedAssignments(cutoff).stream()
                .map(JpaServiceRequestRepository::toDomain)
                .toList();
    }

    @Override
    public long countAssignmentsByProviderIdAndStatus(UUID providerId, AssignmentStatus status) {
        return springDataAssignments.countByProviderIdAndStatus(providerId, status);
    }

    private static ServiceRequest toDomain(ServiceRequestEntity entity) {
        List<Assignment> assignments = entity.getAssignments().stream()
                .map(JpaServiceRequestRepository::toAssignmentDomain)
                .toList();
        return new ServiceRequest(
                entity.getId(),
                entity.getRequesterId(),
                entity.getMeasureId(),
                entity.getBeneficiaryType(),
                entity.getHouseholdSize(),
                entity.getDetails(),
                entity.getStatus(),
                entity.getRejectionReason(),
                entity.getCreatedAt(),
                entity.getLastStatusChangeAt(),
                entity.getRequesterSeenAt(),
                entity.getUpdatedAt(),
                assignments,
                entity.getVersion()
        );
    }

    private static Assignment toAssignmentDomain(AssignmentEntity e) {
        AppointmentDetails appointment = null;
        if (e.getAppointmentModality() != null) {
            appointment = new AppointmentDetails(
                    e.getAppointmentDate(),
                    e.getAppointmentStartTime(),
                    e.getAppointmentEndTime(),
                    e.getAppointmentModality(),
                    e.getAppointmentLocation(),
                    e.getAppointmentContactPerson(),
                    e.getAppointmentVideoCallLink()
            );
        }
        return new Assignment(
                e.getId(),
                e.getProviderId(),
                e.getStatus(),
                appointment,
                e.getProposedAt(),
                e.getRespondedAt(),
                e.getProviderReason(),
                e.getClosedAt(),
                e.getSuggestedMeasureId()
        );
    }
}
