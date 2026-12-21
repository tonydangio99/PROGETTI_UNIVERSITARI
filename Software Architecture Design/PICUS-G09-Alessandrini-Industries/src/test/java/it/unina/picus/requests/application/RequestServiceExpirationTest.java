package it.unina.picus.requests.application;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.organizations.api.AvailabilityReservationService;
import it.unina.picus.organizations.api.AvailabilitySlotDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.requests.domain.AppointmentModality;
import it.unina.picus.requests.domain.Assignment;
import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.RequestStatus;
import it.unina.picus.requests.domain.ServiceRequest;
import it.unina.picus.requests.domain.ServiceRequestRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ADR-035: test applicativi per la scadenza automatica degli incarichi e il blocco delle risposte tardive.
 */
class RequestServiceExpirationTest {

    private static final Duration TIMEOUT = Duration.ofHours(72);
    private static final Instant PROPOSED_AT = Instant.parse("2026-12-01T10:00:00Z");

    private final ServiceRequestRepository requests = mock(ServiceRequestRepository.class);
    private final CatalogQueryService catalog = mock(CatalogQueryService.class);
    private final RecipientQueryService recipients = mock(RecipientQueryService.class);
    private final CurrentUserProvider currentUser = mock(CurrentUserProvider.class);
    private final AvailabilityReservationService reservations = mock(AvailabilityReservationService.class);

    private RequestService serviceAt(Instant now) {
        return new RequestService(
                requests, catalog, recipients, currentUser, reservations,
                TIMEOUT, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void expireOverdueAssignmentsMarksExpiredAndSaves() {
        Instant now = PROPOSED_AT.plus(Duration.ofHours(73));
        ServiceRequest request = ServiceRequest.submit(
                UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null, PROPOSED_AT.minusSeconds(60));
        Assignment assignment = request.assignTo(UUID.randomUUID(), PROPOSED_AT);

        when(requests.findWithExpiredProposedAssignments(now.minus(TIMEOUT))).thenReturn(List.of(request));

        int expired = serviceAt(now).expireOverdueAssignments();

        assertThat(expired).isEqualTo(1);
        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.SCADUTO);
        assertThat(assignment.getProviderReason()).isEqualTo("Incarico scaduto per mancata risposta entro 72 ore");
        assertThat(assignment.getClosedAt()).isEqualTo(now);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(request.isAssignable()).isTrue();
        verify(requests).save(request);
    }

    @Test
    void declineAssignmentRejectsOverdueProposalEvenBeforeJobRuns() {
        UUID providerId = UUID.randomUUID();
        ServiceRequest request = ServiceRequest.submit(
                UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null, PROPOSED_AT.minusSeconds(60));
        Assignment assignment = request.assignTo(providerId, PROPOSED_AT);

        when(currentUser.currentUserId()).thenReturn(providerId);
        when(requests.findByAssignmentIdAndProviderId(assignment.getId(), providerId))
                .thenReturn(Optional.of(request));

        RequestService lateService = serviceAt(PROPOSED_AT.plus(Duration.ofHours(72)).plusSeconds(1));

        assertThatThrownBy(() -> lateService.declineAssignment(assignment.getId(), "Troppo tardi"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("scaduto");
        verify(requests, never()).save(any());
    }

    @Test
    void acceptAssignmentRejectsOverdueProposalEvenBeforeJobRuns() {
        UUID providerId = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        ServiceRequest request = ServiceRequest.submit(
                UUID.randomUUID(), measureId, BeneficiaryType.PERSONA, null, PROPOSED_AT.minusSeconds(60));
        Assignment assignment = request.assignTo(providerId, PROPOSED_AT);

        when(currentUser.currentUserId()).thenReturn(providerId);
        when(requests.findByAssignmentIdAndProviderId(assignment.getId(), providerId))
                .thenReturn(Optional.of(request));
        when(recipients.findAvailabilitiesByOperatorId(providerId)).thenReturn(List.of(
                new AvailabilitySlotDto(slotId, measureId, "Misura", LocalDate.of(2026, 12, 20),
                        LocalTime.of(10, 0), LocalTime.of(11, 0), false)));

        RequestService lateService = serviceAt(PROPOSED_AT.plus(Duration.ofHours(72)).plusSeconds(1));

        assertThatThrownBy(() -> lateService.acceptAssignment(
                assignment.getId().toString(), slotId.toString(),
                AppointmentModality.PRESENZA, "Via Roma 1", "Referente", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("scaduto");
        verify(requests, never()).save(any());
        verify(reservations, never()).reserve(any(), any(), any());
    }
}
