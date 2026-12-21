package it.unina.picus.requests.infrastructure;

import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.RequestStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "service_requests",
        indexes = @Index(name = "idx_service_requests_requester_created", columnList = "requester_id, created_at"))
class ServiceRequestEntity {

    @Id
    private UUID id;

    @Column(name = "requester_id", nullable = false)
    private UUID requesterId;

    @Column(name = "measure_id", nullable = false)
    private UUID measureId;

    @Enumerated(EnumType.STRING)
    @Column(name = "beneficiary_type", nullable = false)
    private BeneficiaryType beneficiaryType;

    @Column(name = "household_size")
    private Integer householdSize;

    @Column(name = "details", length = 1000)
    private String details;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RequestStatus status;

    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_status_change_at", nullable = false)
    private Instant lastStatusChangeAt;

    @Column(name = "requester_seen_at", nullable = false)
    private Instant requesterSeenAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    @OneToMany(mappedBy = "request", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("proposedAt DESC")
    private List<AssignmentEntity> assignments = new ArrayList<>();

    protected ServiceRequestEntity() {
    }

    ServiceRequestEntity(UUID id,
                         UUID requesterId,
                         UUID measureId,
                         BeneficiaryType beneficiaryType,
                         Integer householdSize,
                         String details,
                         RequestStatus status,
                         String rejectionReason,
                         Instant createdAt,
                         Instant lastStatusChangeAt,
                         Instant requesterSeenAt,
                         Instant updatedAt,
                         Long version) {
        this.id = id;
        this.requesterId = requesterId;
        this.measureId = measureId;
        this.beneficiaryType = beneficiaryType;
        this.householdSize = householdSize;
        this.details = details;
        this.status = status;
        this.rejectionReason = rejectionReason;
        this.createdAt = createdAt;
        this.lastStatusChangeAt = lastStatusChangeAt;
        this.requesterSeenAt = requesterSeenAt;
        this.updatedAt = updatedAt;
        this.version = version;
    }

    void addAssignment(AssignmentEntity assignment) {
        assignment.attachTo(this);
        this.assignments.add(assignment);
    }

    UUID getId() { return id; }
    UUID getRequesterId() { return requesterId; }
    UUID getMeasureId() { return measureId; }
    BeneficiaryType getBeneficiaryType() { return beneficiaryType; }
    Integer getHouseholdSize() { return householdSize; }
    String getDetails() { return details; }
    RequestStatus getStatus() { return status; }
    String getRejectionReason() { return rejectionReason; }
    Instant getCreatedAt() { return createdAt; }
    Instant getLastStatusChangeAt() { return lastStatusChangeAt; }
    Instant getRequesterSeenAt() { return requesterSeenAt; }
    Instant getUpdatedAt() { return updatedAt; }
    Long getVersion() { return version; }
    List<AssignmentEntity> getAssignments() { return assignments; }
}
