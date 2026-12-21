package it.unina.picus.requests.infrastructure;

import it.unina.picus.requests.domain.AppointmentModality;
import it.unina.picus.requests.domain.AssignmentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "request_assignments",
        indexes = @Index(name = "idx_request_assignments_provider_status", columnList = "provider_id, status"))
class AssignmentEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false, foreignKey = @ForeignKey(name = "fk_assignments_request"))
    private ServiceRequestEntity request;

    @Column(name = "provider_id", nullable = false)
    private UUID providerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AssignmentStatus status;

    @Column(name = "proposed_at", nullable = false)
    private Instant proposedAt;

    @Column(name = "responded_at")
    private Instant respondedAt;

    @Column(name = "appointment_date")
    private LocalDate appointmentDate;

    @Column(name = "appointment_start_time")
    private LocalTime appointmentStartTime;

    @Column(name = "appointment_end_time")
    private LocalTime appointmentEndTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "appointment_modality")
    private AppointmentModality appointmentModality;

    @Column(name = "appointment_location", length = 500)
    private String appointmentLocation;

    @Column(name = "appointment_contact_person", length = 255)
    private String appointmentContactPerson;

    @Column(name = "appointment_video_call_link", length = 500)
    private String appointmentVideoCallLink;

    /** ADR-032: motivazione dell'erogatore per la rinuncia (US#90) o la mancata erogazione (US#92). */
    @Column(name = "provider_reason", length = 255)
    private String providerReason;

    /** ADR-032: momento della rinuncia (US#90) o della registrazione dell'esito (US#92). */
    @Column(name = "closed_at")
    private Instant closedAt;

    /** US#92, ADR-032: misura del catalogo suggerita dall'erogatore come passo successivo. */
    @Column(name = "suggested_measure_id")
    private UUID suggestedMeasureId;

    protected AssignmentEntity() {
    }

    AssignmentEntity(UUID id,
                     UUID providerId,
                     AssignmentStatus status,
                     Instant proposedAt,
                     Instant respondedAt,
                     LocalDate appointmentDate,
                     LocalTime appointmentStartTime,
                     LocalTime appointmentEndTime,
                     AppointmentModality appointmentModality,
                     String appointmentLocation,
                     String appointmentContactPerson,
                     String appointmentVideoCallLink,
                     String providerReason,
                     Instant closedAt,
                     UUID suggestedMeasureId) {
        this.id = id;
        this.providerId = providerId;
        this.status = status;
        this.proposedAt = proposedAt;
        this.respondedAt = respondedAt;
        this.appointmentDate = appointmentDate;
        this.appointmentStartTime = appointmentStartTime;
        this.appointmentEndTime = appointmentEndTime;
        this.appointmentModality = appointmentModality;
        this.appointmentLocation = appointmentLocation;
        this.appointmentContactPerson = appointmentContactPerson;
        this.appointmentVideoCallLink = appointmentVideoCallLink;
        this.providerReason = providerReason;
        this.closedAt = closedAt;
        this.suggestedMeasureId = suggestedMeasureId;
    }

    void attachTo(ServiceRequestEntity request) {
        this.request = request;
    }

    UUID getId() { return id; }
    UUID getProviderId() { return providerId; }
    AssignmentStatus getStatus() { return status; }
    Instant getProposedAt() { return proposedAt; }
    Instant getRespondedAt() { return respondedAt; }
    LocalDate getAppointmentDate() { return appointmentDate; }
    LocalTime getAppointmentStartTime() { return appointmentStartTime; }
    LocalTime getAppointmentEndTime() { return appointmentEndTime; }
    AppointmentModality getAppointmentModality() { return appointmentModality; }
    String getAppointmentLocation() { return appointmentLocation; }
    String getAppointmentContactPerson() { return appointmentContactPerson; }
    String getAppointmentVideoCallLink() { return appointmentVideoCallLink; }
    String getProviderReason() { return providerReason; }
    Instant getClosedAt() { return closedAt; }
    UUID getSuggestedMeasureId() { return suggestedMeasureId; }
}
