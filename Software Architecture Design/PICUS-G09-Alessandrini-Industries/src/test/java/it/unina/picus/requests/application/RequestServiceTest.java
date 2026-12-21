package it.unina.picus.requests.application;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.AvailabilityReservationService;
import it.unina.picus.organizations.api.AvailabilitySlotDto;
import it.unina.picus.organizations.api.GeoPointDto;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.requests.api.PendingAssignmentNotificationDto;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.requests.domain.AppointmentDetails;
import it.unina.picus.requests.domain.AppointmentModality;
import it.unina.picus.requests.domain.Assignment;
import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.RequestStatus;
import it.unina.picus.requests.domain.ServiceRequest;
import it.unina.picus.requests.domain.ServiceRequestRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RequestServiceTest {

    private final ServiceRequestRepository requests = mock(ServiceRequestRepository.class);
    private final CatalogQueryService catalog = mock(CatalogQueryService.class);
    private final RecipientQueryService recipients = mock(RecipientQueryService.class);
    private final CurrentUserProvider currentUser = mock(CurrentUserProvider.class);
    private final RecordingReservationService reservations = new RecordingReservationService();

    private final RequestService service = new RequestService(
            requests, catalog, recipients, currentUser, reservations);

    @Test
    void submitRequestSavesOnlyForActiveMeasure() {
        UUID optId = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();
        when(currentUser.currentUserId()).thenReturn(optId);
        when(catalog.isActive(measureId)).thenReturn(true);

        UUID createdId = service.submitRequest(measureId, BeneficiaryType.NUCLEO, 3, "  Note operative di esempio ");

        ArgumentCaptor<ServiceRequest> captor = ArgumentCaptor.forClass(ServiceRequest.class);
        verify(requests).save(captor.capture());
        ServiceRequest saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(createdId);
        assertThat(saved.getRequesterId()).isEqualTo(optId);
        assertThat(saved.getMeasureId()).isEqualTo(measureId);
        assertThat(saved.getBeneficiaryType()).isEqualTo(BeneficiaryType.NUCLEO);
        assertThat(saved.getHouseholdSize()).isEqualTo(3);
        assertThat(saved.getDetails()).isEqualTo("Note operative di esempio");
        assertThat(saved.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
    }

    @Test
    void submitRequestRejectsInactiveMeasure() {
        UUID measureId = UUID.randomUUID();
        when(catalog.isActive(measureId)).thenReturn(false);

        assertThatThrownBy(() -> service.submitRequest(measureId, BeneficiaryType.PERSONA, null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(requests, never()).save(any());
    }

    @Test
    void getRequestsForCurrentOptMarksUnseenAsSeenAndMasksInternalAssignments() {
        UUID optId = UUID.randomUUID();
        UUID providerId = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();
        ServiceRequest req = ServiceRequest.submit(optId, measureId, BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(600));
        Assignment a = req.assignTo(providerId, Instant.now().minusSeconds(300));
        AppointmentDetails appt = AppointmentDetails.remote(
                LocalDate.of(2026, 12, 3), LocalTime.of(10, 0), LocalTime.of(11, 0), "https://meet.test/1");
        req.acceptAssignment(a.getId(), appt, Instant.now().minusSeconds(60));

        when(currentUser.currentUserId()).thenReturn(optId);
        when(requests.findByRequesterIdOrderByCreatedAtDesc(optId)).thenReturn(List.of(req));
        when(catalog.findByIds(Set.of(measureId))).thenReturn(List.of(
                new MeasureDto(measureId, "Tutela legale", "Tutela", "", true)));

        List<RequesterRequestView> result = service.getRequestsForCurrentOpt();

        assertThat(result).hasSize(1);
        RequesterRequestView view = result.getFirst();
        assertThat(view.status()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(view.updatedSinceLastVisit()).isTrue();
        assertThat(view.measureName()).isEqualTo("Tutela legale");
        assertThat(view.appointment().videoCallLink()).isEqualTo("https://meet.test/1");
        verify(requests).save(req);
        assertThat(req.hasUnseenUpdate()).isFalse();
    }

    @Test
    void getAssignmentsForCurrentProviderIncludesRequesterCityAndEligibleSlotsOnlyForProposed() {
        UUID providerId = UUID.randomUUID();
        UUID otherProviderId = UUID.randomUUID();
        UUID requesterId = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();
        UUID otherMeasureId = UUID.randomUUID();

        ServiceRequest req = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.NUCLEO, 2,
                "Richiesta urgente per colloquio", Instant.now().minusSeconds(300));
        Assignment declinedByOther = req.assignTo(otherProviderId, Instant.now().minusSeconds(200));
        req.declineAssignment(declinedByOther.getId(), "Sede al completo", Instant.now().minusSeconds(150));
        Assignment mine = req.assignTo(providerId, Instant.now().minusSeconds(100));

        UUID freeSlotId = UUID.randomUUID();
        LocalDate future = LocalDate.now().plusDays(4);
        List<AvailabilitySlotDto> slots = List.of(
                new AvailabilitySlotDto(freeSlotId, measureId, "Sostegno", future, LocalTime.of(9, 0), LocalTime.of(10, 0), false),
                new AvailabilitySlotDto(UUID.randomUUID(), measureId, "Sostegno", future, LocalTime.of(10, 0), LocalTime.of(11, 0), true),
                new AvailabilitySlotDto(UUID.randomUUID(), otherMeasureId, "Altra", future, LocalTime.of(11, 0), LocalTime.of(12, 0), false),
                new AvailabilitySlotDto(UUID.randomUUID(), measureId, "Sostegno", LocalDate.now().minusDays(1), LocalTime.of(9, 0), LocalTime.of(10, 0), false)
        );

        when(currentUser.currentUserId()).thenReturn(providerId);
        when(requests.findByProviderIdOrderByCreatedAtDesc(providerId)).thenReturn(List.of(req));
        when(catalog.findByIds(Set.of(measureId))).thenReturn(List.of(
                new MeasureDto(measureId, "Sostegno psicologico", "Salute", "", true)));
        when(recipients.findCitiesByIds(Set.of(requesterId))).thenReturn(Map.of(requesterId, "Aversa (CE)"));
        when(recipients.findAvailabilitiesByOperatorId(providerId)).thenReturn(slots);

        List<ProviderAssignmentView> result = service.getAssignmentsForCurrentProvider();

        assertThat(result).hasSize(1);
        ProviderAssignmentView view = result.getFirst();
        assertThat(view.assignmentId()).isEqualTo(mine.getId());
        assertThat(view.requesterCity()).isEqualTo("Aversa (CE)");
        assertThat(view.requestDetails()).isEqualTo("Richiesta urgente per colloquio");
        assertThat(view.status()).isEqualTo(AssignmentStatus.PROPOSTO);
        assertThat(view.availableSlots()).containsExactly(
                new SlotOptionView(freeSlotId, future, LocalTime.of(9, 0), LocalTime.of(10, 0)));
    }

    @Test
    void pendingAssignmentsForCurrentProviderReturnsOnlyProposedAsNotificationDtos() {
        UUID providerId = UUID.randomUUID();
        UUID requesterId = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();

        ServiceRequest proposed = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(300));
        proposed.assignTo(providerId, Instant.now().minusSeconds(200));

        ServiceRequest accepted = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(290));
        Assignment acceptedAssignment = accepted.assignTo(providerId, Instant.now().minusSeconds(190));
        accepted.acceptAssignment(acceptedAssignment.getId(),
                AppointmentDetails.inPerson(LocalDate.now().plusDays(4), LocalTime.of(9, 0), LocalTime.of(10, 0),
                        "Sede", "Referente"),
                Instant.now().minusSeconds(180));

        when(currentUser.currentUserId()).thenReturn(providerId);
        when(requests.findByProviderIdOrderByCreatedAtDesc(providerId)).thenReturn(List.of(proposed, accepted));
        when(catalog.findByIds(Set.of(measureId))).thenReturn(List.of(
                new MeasureDto(measureId, "Sostegno psicologico", "Salute", "", true)));
        when(recipients.findCitiesByIds(Set.of(requesterId))).thenReturn(Map.of(requesterId, "Aversa (CE)"));
        when(recipients.findAvailabilitiesByOperatorId(providerId)).thenReturn(List.of());

        List<PendingAssignmentNotificationDto> result = service.pendingAssignmentsForCurrentProvider();

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().measureName()).isEqualTo("Sostegno psicologico");
        assertThat(result.getFirst().requesterCity()).isEqualTo("Aversa (CE)");
        assertThat(result.getFirst().proposedAt()).isNotNull();
    }

    @Test
    void acceptAssignmentReservesSlotForBothOptAndOperatore() {
        verifyReservationOnAccept(UUID.randomUUID());
        reservations.reservedCalls.clear();
        verifyReservationOnAccept(UUID.randomUUID());
    }

    private void verifyReservationOnAccept(UUID providerId) {
        UUID measureId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        LocalDate slotDate = LocalDate.now().plusDays(5);
        LocalTime slotStart = LocalTime.of(9, 30);
        LocalTime slotEnd = LocalTime.of(10, 30);

        ServiceRequest req = ServiceRequest.submit(UUID.randomUUID(), measureId, BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        Assignment assignment = req.assignTo(providerId, Instant.now().minusSeconds(60));

        when(currentUser.currentUserId()).thenReturn(providerId);
        when(requests.findByAssignmentIdAndProviderId(assignment.getId(), providerId))
                .thenReturn(Optional.of(req));
        when(recipients.findAvailabilitiesByOperatorId(providerId)).thenReturn(List.of(
                new AvailabilitySlotDto(slotId, measureId, "Sostegno", slotDate, slotStart, slotEnd, false)));

        service.acceptAssignment(
                assignment.getId().toString(),
                slotId.toString(),
                AppointmentModality.PRESENZA,
                "Sede Erogatore",
                "Maria",
                null
        );

        assertThat(req.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(req.acceptedAppointment()).isPresent();
        assertThat(req.acceptedAppointment().get().date()).isEqualTo(slotDate);
        assertThat(req.acceptedAppointment().get().startTime()).isEqualTo(slotStart);
        assertThat(req.acceptedAppointment().get().endTime()).isEqualTo(slotEnd);
        assertThat(reservations.reservedCalls)
                .containsExactly(new ReservationCall(providerId, slotId, assignment.getId()));
        verify(requests).save(req);
    }

    @Test
    void acceptAssignmentRejectsUnavailableSlotsWithoutChangingRequest() {
        UUID providerId = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();
        UUID otherMeasureId = UUID.randomUUID();
        UUID bookedSlotId = UUID.randomUUID();
        UUID otherMeasureSlotId = UUID.randomUUID();
        UUID pastSlotId = UUID.randomUUID();
        UUID otherProviderSlotId = UUID.randomUUID();
        LocalDate future = LocalDate.now().plusDays(3);

        ServiceRequest req = ServiceRequest.submit(UUID.randomUUID(), measureId, BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        Assignment assignment = req.assignTo(providerId, Instant.now().minusSeconds(60));

        when(currentUser.currentUserId()).thenReturn(providerId);
        when(requests.findByAssignmentIdAndProviderId(assignment.getId(), providerId))
                .thenReturn(Optional.of(req));
        when(recipients.findAvailabilitiesByOperatorId(providerId)).thenReturn(List.of(
                new AvailabilitySlotDto(bookedSlotId, measureId, "Sostegno", future, LocalTime.of(9, 0), LocalTime.of(10, 0), true),
                new AvailabilitySlotDto(otherMeasureSlotId, otherMeasureId, "Altro", future, LocalTime.of(10, 0), LocalTime.of(11, 0), false),
                new AvailabilitySlotDto(pastSlotId, measureId, "Sostegno", LocalDate.now().minusDays(2), LocalTime.of(9, 0), LocalTime.of(10, 0), false)
        ));

        for (UUID badSlotId : List.of(otherProviderSlotId, bookedSlotId, otherMeasureSlotId, pastSlotId)) {
            assertThatThrownBy(() -> service.acceptAssignment(
                    assignment.getId().toString(), badSlotId.toString(),
                    AppointmentModality.DISTANZA, null, null, "https://meet.test/1"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Lo slot selezionato non è disponibile");
        }

        assertThat(req.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);
        assertThat(reservations.reservedCalls).isEmpty();
        verify(requests, never()).save(any());
    }

    @Test
    void acceptAssignmentDoesNotSaveIfReservationThrowsException() {
        UUID providerId = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        LocalDate future = LocalDate.now().plusDays(5);

        ServiceRequest req = ServiceRequest.submit(UUID.randomUUID(), measureId, BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        Assignment assignment = req.assignTo(providerId, Instant.now().minusSeconds(60));

        when(currentUser.currentUserId()).thenReturn(providerId);
        when(requests.findByAssignmentIdAndProviderId(assignment.getId(), providerId))
                .thenReturn(Optional.of(req));
        when(recipients.findAvailabilitiesByOperatorId(providerId)).thenReturn(List.of(
                new AvailabilitySlotDto(slotId, measureId, "Sostegno", future, LocalTime.of(9, 0), LocalTime.of(10, 0), false)));
        reservations.exceptionToThrow = new IllegalStateException("Slot già prenotato");

        AppointmentDetails details = AppointmentDetails.inPerson(
                future, LocalTime.of(9, 0), LocalTime.of(10, 0), "Studio", "Dr. Rossi");

        assertThatThrownBy(() -> service.acceptAssignment(assignment.getId().toString(), slotId.toString(), details))
                .isInstanceOf(IllegalStateException.class);
        verify(requests, never()).save(any());
    }

    @Test
    void declineAssignmentUpdatesAssignmentOnlyAndNotRequestStatus() {
        UUID providerId = UUID.randomUUID();
        ServiceRequest req = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        Assignment assignment = req.assignTo(providerId, Instant.now().minusSeconds(60));

        when(currentUser.currentUserId()).thenReturn(providerId);
        when(requests.findByAssignmentIdAndProviderId(assignment.getId(), providerId))
                .thenReturn(Optional.of(req));

        service.declineAssignment(assignment.getId().toString(), "  Sede al completo  ");

        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.RIFIUTATO);
        assertThat(assignment.getProviderReason()).isEqualTo("Sede al completo");
        assertThat(req.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        verify(requests).save(req);
    }

    @Test
    void malformedOrCrossUserAssignmentThrowsNotFound() {
        UUID me = UUID.randomUUID();
        UUID otherAssignmentId = UUID.randomUUID();
        when(currentUser.currentUserId()).thenReturn(me);
        when(requests.findByAssignmentIdAndProviderId(otherAssignmentId, me)).thenReturn(Optional.empty());
        when(requests.existsAssignmentById(otherAssignmentId)).thenReturn(true);

        assertThatThrownBy(() -> service.declineAssignment("not-a-uuid", "Sede al completo"))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.declineAssignment(otherAssignmentId.toString(), "Sede al completo"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void cancelAsRequesterCancelsInAttesaAndWithdrawsProposedWithoutReleasingSlot() {
        UUID optId = UUID.randomUUID();
        ServiceRequest req = ServiceRequest.submit(optId, UUID.randomUUID(), BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        Assignment proposed = req.assignTo(UUID.randomUUID(), Instant.now().minusSeconds(60));

        when(currentUser.currentUserId()).thenReturn(optId);
        when(requests.findByIdAndRequesterId(req.getId(), optId)).thenReturn(Optional.of(req));

        service.cancelAsRequester(req.getId().toString());

        assertThat(req.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(proposed.getStatus()).isEqualTo(AssignmentStatus.RITIRATO);
        assertThat(reservations.releasedAssignmentIds).isEmpty();
        verify(requests).save(req);
    }

    @Test
    void cancelAsRequesterCancelsProgrammataAndReleasesBookedSlot() {
        UUID optId = UUID.randomUUID();
        UUID providerId = UUID.randomUUID();
        ServiceRequest req = ServiceRequest.submit(optId, UUID.randomUUID(), BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        Assignment accepted = req.assignTo(providerId, Instant.now().minusSeconds(60));
        req.acceptAssignment(accepted.getId(),
                AppointmentDetails.remote(LocalDate.now().plusDays(3), LocalTime.of(10, 0), LocalTime.of(11, 0), "https://meet.test/1"),
                Instant.now().minusSeconds(30));

        when(currentUser.currentUserId()).thenReturn(optId);
        when(requests.findByIdAndRequesterId(req.getId(), optId)).thenReturn(Optional.of(req));

        service.cancelAsRequester(req.getId().toString());

        assertThat(req.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(accepted.getStatus()).isEqualTo(AssignmentStatus.RITIRATO);
        assertThat(reservations.releasedAssignmentIds).containsExactly(accepted.getId());
        verify(requests).save(req);
    }

    @Test
    void cancelAsRequesterRejectsTerminalStatesWithoutSavingOrReleasing() {
        UUID optId = UUID.randomUUID();
        ServiceRequest rejected = ServiceRequest.submit(optId, UUID.randomUUID(), BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        rejected.reject("Motivazione valida", Instant.now().minusSeconds(60));

        when(currentUser.currentUserId()).thenReturn(optId);
        when(requests.findByIdAndRequesterId(rejected.getId(), optId)).thenReturn(Optional.of(rejected));

        assertThatThrownBy(() -> service.cancelAsRequester(rejected.getId().toString()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(rejected.getStatus()).isEqualTo(RequestStatus.RIFIUTATA);
        assertThat(reservations.releasedAssignmentIds).isEmpty();
        verify(requests, never()).save(any());
    }

    @Test
    void cancelAsRequesterThrowsNotFoundForMalformedOrCrossUserRequest() {
        UUID optId = UUID.randomUUID();
        UUID otherRequestId = UUID.randomUUID();
        when(currentUser.currentUserId()).thenReturn(optId);
        when(requests.findByIdAndRequesterId(otherRequestId, optId)).thenReturn(Optional.empty());
        when(requests.existsById(otherRequestId)).thenReturn(true);

        assertThatThrownBy(() -> service.cancelAsRequester("not-a-uuid"))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.cancelAsRequester(otherRequestId.toString()))
                .isInstanceOf(NotFoundException.class);
        verify(requests, never()).save(any());
    }

    @Test
    void cancelAsBancoRequiresBancoRole() {
        when(currentUser.currentRole()).thenReturn(Role.OPT);

        assertThatThrownBy(() -> service.cancelAsBanco(UUID.randomUUID().toString()))
                .isInstanceOf(AccessDeniedException.class);
        verify(requests, never()).save(any());
    }

    @Test
    void cancelAsBancoCancelsProgrammataAndReleasesBookedSlot() {
        ServiceRequest req = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        Assignment accepted = req.assignTo(UUID.randomUUID(), Instant.now().minusSeconds(60));
        req.acceptAssignment(accepted.getId(),
                AppointmentDetails.inPerson(LocalDate.now().plusDays(4), LocalTime.of(9, 0), LocalTime.of(10, 0), "Sede", "Referente"),
                Instant.now().minusSeconds(30));

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(req.getId())).thenReturn(Optional.of(req));

        service.cancelAsBanco(req.getId().toString());

        assertThat(req.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(accepted.getStatus()).isEqualTo(AssignmentStatus.RITIRATO);
        assertThat(reservations.releasedAssignmentIds).containsExactly(accepted.getId());
        verify(requests).save(req);
    }

    @Test
    void cancelAsBancoThrowsNotFoundForMissingOrMalformedRequest() {
        UUID missingId = UUID.randomUUID();
        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(currentUser.currentUserId()).thenReturn(UUID.randomUUID());
        when(requests.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancelAsBanco("bad-id"))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.cancelAsBanco(missingId.toString()))
                .isInstanceOf(NotFoundException.class);
        verify(requests, never()).save(any());
    }
    // --- Banco: US#35 ---

    @Test
    void getRequestsForBancoListsEveryRequestWithNamesCitiesAndMeasuresReadInBatch() {
        UUID optA = UUID.randomUUID();
        UUID optB = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-11-25T10:00:00Z");
        ServiceRequest newer = ServiceRequest.submit(optB, measureId, BeneficiaryType.NUCLEO, 4, t0.plusSeconds(60));
        newer.assignTo(UUID.randomUUID(), t0.plusSeconds(90));
        ServiceRequest older = ServiceRequest.submit(optA, measureId, BeneficiaryType.PERSONA, null, t0);

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findAllOrderByCreatedAtDesc()).thenReturn(List.of(newer, older));
        when(recipients.findByIds(Set.of(optA, optB))).thenReturn(List.of(
                new RecipientDto(optA, "OPT Aversa", RecipientType.OPT),
                new RecipientDto(optB, "OPT Napoli", RecipientType.OPT)));
        when(recipients.findCitiesByIds(Set.of(optA, optB))).thenReturn(Map.of(optA, "Aversa (CE)", optB, "Napoli (NA)"));
        when(catalog.findByIds(Set.of(measureId))).thenReturn(List.of(
                new MeasureDto(measureId, "Sostegno psicologico", "Salute e Benessere", "", true)));

        List<BancoRequestSummaryView> views = service.getRequestsForBanco(null);

        assertThat(views).extracting(BancoRequestSummaryView::id).containsExactly(newer.getId(), older.getId());
        BancoRequestSummaryView first = views.get(0);
        assertThat(first.requesterName()).isEqualTo("OPT Napoli");
        assertThat(first.requesterCity()).isEqualTo("Napoli (NA)");
        assertThat(first.measureName()).isEqualTo("Sostegno psicologico");
        assertThat(first.hasActiveAssignment()).isTrue();
        assertThat(views.get(1).hasActiveAssignment()).isFalse();
        verify(recipients).findByIds(Set.of(optA, optB));
    }

    @Test
    void getRequestsForBancoFiltersByRequesterAndReturnsEmptyListForUnknownOpt() {
        UUID unknownOpt = UUID.randomUUID();
        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findByRequesterIdOrderByCreatedAtDesc(unknownOpt)).thenReturn(List.of());

        assertThat(service.getRequestsForBanco(unknownOpt)).isEmpty();
        verify(requests, never()).findAllOrderByCreatedAtDesc();
    }

    @Test
    void getRequestDetailForBancoShowsAssignmentHistoryInChronologicalOrder() {
        UUID opt = UUID.randomUUID();
        UUID firstProvider = UUID.randomUUID();
        UUID secondProvider = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-11-25T10:00:00Z");
        ServiceRequest request = ServiceRequest.submit(opt, measureId, BeneficiaryType.PERSONA, null, t0);
        Assignment declined = request.assignTo(firstProvider, t0.plusSeconds(60));
        request.declineAssignment(declined.getId(), "Sede al completo", t0.plusSeconds(120));
        Assignment proposed = request.assignTo(secondProvider, t0.plusSeconds(180));

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(request.getId())).thenReturn(Optional.of(request));
        when(recipients.findByIds(Set.of(opt, firstProvider, secondProvider))).thenReturn(List.of(
                new RecipientDto(opt, "OPT Aversa", RecipientType.OPT),
                new RecipientDto(firstProvider, "Dr. Rossi", RecipientType.OPERATORE)));
        when(recipients.findCitiesByIds(Set.of(opt))).thenReturn(Map.of(opt, "Aversa (CE)"));
        when(catalog.findByIds(Set.of(measureId))).thenReturn(List.of());

        BancoRequestDetailView detail = service.getRequestDetailForBanco(request.getId().toString());

        assertThat(detail.summary().requesterName()).isEqualTo("OPT Aversa");
        assertThat(detail.summary().measureName()).isEqualTo("Misura non disponibile");
        assertThat(detail.assignments()).extracting(AssignmentHistoryItem::assignmentId)
                .containsExactly(declined.getId(), proposed.getId());
        assertThat(detail.assignments().get(0).status()).isEqualTo(AssignmentStatus.RIFIUTATO);
        assertThat(detail.assignments().get(0).providerType()).isEqualTo(RecipientType.OPERATORE);
        // An inactive provider is not returned by findByIds: placeholder name, no type.
        assertThat(detail.assignments().get(1).providerName()).isEqualTo("Ente non disponibile");
        assertThat(detail.assignments().get(1).providerType()).isNull();
    }

    @Test
    void getRequestDetailForBancoThrowsNotFoundForMalformedOrUnknownId() {
        UUID unknown = UUID.randomUUID();
        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getRequestDetailForBanco("not-a-uuid"))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.getRequestDetailForBanco(unknown.toString()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void bancoMethodsAreDeniedToOtherRoles() {
        when(currentUser.currentRole()).thenReturn(Role.OPT);

        assertThatThrownBy(() -> service.getRequestsForBanco(null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.getRequestDetailForBanco(UUID.randomUUID().toString()))
                .isInstanceOf(AccessDeniedException.class);
        verify(requests, never()).findAllOrderByCreatedAtDesc();
        assertThatThrownBy(service::countPendingRequestsForBanco)
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void countPendingRequestsForBancoDelegatesToRepository() {
        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.countPendingWithoutActiveAssignment()).thenReturn(3L);

        assertThat(service.countPendingRequestsForBanco()).isEqualTo(3L);
    }

    // --- Banco: US#38 ---

    @Test
    void getAssignableProvidersForBancoListsActiveProvidersSortedByDistanceFromRequesterThenName() {
        UUID opt = UUID.randomUUID();
        UUID operatore = UUID.randomUUID();
        UUID nearOpt = UUID.randomUUID();
        UUID farOpt = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();
        ServiceRequest request = ServiceRequest.submit(opt, measureId, BeneficiaryType.PERSONA, null, Instant.now());

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(request.getId())).thenReturn(Optional.of(request));
        when(recipients.findActiveByMeasure(measureId)).thenReturn(List.of(
                new RecipientDto(farOpt, "OPT Salerno", RecipientType.OPT),
                new RecipientDto(opt, "OPT Aversa", RecipientType.OPT),
                new RecipientDto(operatore, "Dr. Rossi", RecipientType.OPERATORE),
                new RecipientDto(nearOpt, "OPT Napoli", RecipientType.OPT)));
        Set<UUID> candidateIds = Set.of(farOpt, operatore, nearOpt);
        when(recipients.findCitiesByIds(candidateIds)).thenReturn(Map.of(
                nearOpt, "Napoli (NA)",
                farOpt, "Salerno (SA)"));
        when(recipients.findDistancesFromRequester(opt, candidateIds)).thenReturn(Map.of(
                nearOpt, 14.5,
                farOpt, 62.0));
        GeoPointDto napoli = new GeoPointDto(40.8518, 14.2681);
        when(recipients.findCoordinatesByIds(candidateIds)).thenReturn(Map.of(nearOpt, napoli));

        List<ProviderOptionView> options = service.getAssignableProvidersForBanco(request.getId().toString());

        assertThat(options).extracting(ProviderOptionView::id).containsExactly(nearOpt, farOpt, operatore);
        assertThat(options).extracting(ProviderOptionView::location).containsExactly(napoli, null, null);
        assertThat(options.get(0).city()).isEqualTo("Napoli (NA)");
        assertThat(options.get(0).distanceKm()).isEqualTo(14.5);
        assertThat(options.get(0).formattedDistance()).isEqualTo("14,5 km");
        assertThat(options.get(1).city()).isEqualTo("Salerno (SA)");
        assertThat(options.get(1).formattedDistance()).isEqualTo("62,0 km");
        assertThat(options.get(2).type()).isEqualTo(RecipientType.OPERATORE);
        assertThat(options.get(2).city()).isEqualTo("Comune non disponibile");
        assertThat(options.get(2).distanceKm()).isNull();
        assertThat(options.get(2).formattedDistance()).isEqualTo("Distanza n.d.");
        assertThat(new ProviderOptionView(opt, "OPT Aversa", RecipientType.OPT, "Aversa (CE)", 0.0, null).formattedDistance())
                .isEqualTo("0 km");
    }

    @Test
    void providerOptionTypeLabelShowsSpecificOperatorRole() {
        UUID id = UUID.randomUUID();

        assertThat(new ProviderOptionView(id, "OPT Aversa", RecipientType.OPT, "Aversa (CE)", 0.0, null).typeLabel())
                .isEqualTo("OPT");
        assertThat(new ProviderOptionView(id, "Dr. Marco Rossi", RecipientType.OPERATORE, "Napoli (NA)", 1.0, null,
                null, OperatorCategory.INTERNO_BANCO).typeLabel())
                .isEqualTo("Operatore interno al Banco");
        assertThat(new ProviderOptionView(id, "Avv. Laura Bianchi", RecipientType.OPERATORE, "Napoli (NA)", 1.0, null,
                null, OperatorCategory.ESTERNO_BANCO).typeLabel())
                .isEqualTo("Operatore esterno al Banco");
        assertThat(new ProviderOptionView(id, "Dott.ssa Elena Conti", RecipientType.OPERATORE, "Avellino (AV)", 1.0, null,
                null, OperatorCategory.ESTERNO_OPT).typeLabel())
                .isEqualTo("Operatore esterno appartenente a una OPT");
        // Ripiego legacy: vecchio qualificatore nel nome, come il ruolo attivo negli account
        assertThat(new ProviderOptionView(id, "Mario Rossi (Operatore Interno)", RecipientType.OPERATORE,
                "Napoli (NA)", 1.0, null).typeLabel())
                .isEqualTo("Operatore Interno");
        assertThat(new ProviderOptionView(id, "Mario Rossi", RecipientType.OPERATORE, "Napoli (NA)", 1.0, null).typeLabel())
                .isEqualTo("Operatore");
    }

    @Test
    void getRequesterLocationForBancoReturnsCoordinatesOfTheRequesterMunicipality() {
        UUID opt = UUID.randomUUID();
        ServiceRequest request = ServiceRequest.submit(
                opt, UUID.randomUUID(), BeneficiaryType.PERSONA, null, Instant.now());
        ServiceRequest unknownCity = ServiceRequest.submit(
                UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null, Instant.now());
        GeoPointDto aversa = new GeoPointDto(40.9730, 14.2063);

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(request.getId())).thenReturn(Optional.of(request));
        when(requests.findById(unknownCity.getId())).thenReturn(Optional.of(unknownCity));
        when(recipients.findCoordinatesByIds(Set.of(opt))).thenReturn(Map.of(opt, aversa));

        assertThat(service.getRequesterLocationForBanco(request.getId().toString())).contains(aversa);
        assertThat(service.getRequesterLocationForBanco(unknownCity.getId().toString())).isEmpty();
    }

    @Test
    void getAssignableProvidersForBancoIsEmptyWhenRequestIsNotAssignable() {
        UUID measureId = UUID.randomUUID();
        ServiceRequest alreadyProposed = ServiceRequest.submit(
                UUID.randomUUID(), measureId, BeneficiaryType.PERSONA, null, Instant.now());
        alreadyProposed.assignTo(UUID.randomUUID(), Instant.now());
        ServiceRequest rejected = ServiceRequest.submit(
                UUID.randomUUID(), measureId, BeneficiaryType.PERSONA, null, Instant.now());
        rejected.reject("Fuori ambito", Instant.now());

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(alreadyProposed.getId())).thenReturn(Optional.of(alreadyProposed));
        when(requests.findById(rejected.getId())).thenReturn(Optional.of(rejected));

        assertThat(service.getAssignableProvidersForBanco(alreadyProposed.getId().toString())).isEmpty();
        assertThat(service.getAssignableProvidersForBanco(rejected.getId().toString())).isEmpty();
        verify(recipients, never()).findActiveByMeasure(any());
    }

    @Test
    void assignToProviderCreatesProposedAssignmentForAnEligibleProvider() {
        UUID opt = UUID.randomUUID();
        UUID operatore = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();
        ServiceRequest request = ServiceRequest.submit(opt, measureId, BeneficiaryType.NUCLEO, 3, Instant.now());

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(request.getId())).thenReturn(Optional.of(request));
        when(recipients.findActiveByMeasure(measureId)).thenReturn(List.of(
                new RecipientDto(operatore, "Dr. Rossi", RecipientType.OPERATORE)));

        service.assignToProvider(request.getId().toString(), operatore);

        verify(requests).save(request);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(request.getAssignments()).singleElement().satisfies(a -> {
            assertThat(a.getProviderId()).isEqualTo(operatore);
            assertThat(a.getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);
        });
        assertThat(request.isAssignable()).isFalse();
    }

    @Test
    void assignToProviderRejectsIneligibleProvidersWithoutSaving() {
        UUID opt = UUID.randomUUID();
        UUID measureId = UUID.randomUUID();
        ServiceRequest request = ServiceRequest.submit(opt, measureId, BeneficiaryType.PERSONA, null, Instant.now());

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(request.getId())).thenReturn(Optional.of(request));
        when(recipients.findActiveByMeasure(measureId)).thenReturn(List.of(
                new RecipientDto(opt, "OPT Aversa", RecipientType.OPT)));

        String id = request.getId().toString();
        // Not offering the measure / inactive, the requester itself, or no provider at all.
        assertThatThrownBy(() -> service.assignToProvider(id, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("L'erogatore selezionato non è attivo o non offre questa misura");
        assertThatThrownBy(() -> service.assignToProvider(id, opt))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.assignToProvider(id, null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(requests, never()).save(any());
        assertThat(request.getAssignments()).isEmpty();
    }

    @Test
    void assignToProviderRefusesRequestsWithAnActiveAssignment() {
        UUID measureId = UUID.randomUUID();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        ServiceRequest request = ServiceRequest.submit(
                UUID.randomUUID(), measureId, BeneficiaryType.PERSONA, null, Instant.now());
        request.assignTo(first, Instant.now());

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(request.getId())).thenReturn(Optional.of(request));
        when(recipients.findActiveByMeasure(measureId)).thenReturn(List.of(
                new RecipientDto(second, "Dr. Bianchi", RecipientType.OPERATORE)));

        assertThatThrownBy(() -> service.assignToProvider(request.getId().toString(), second))
                .isInstanceOf(IllegalStateException.class);
        verify(requests, never()).save(any());
    }

    @Test
    void assignToProviderRequiresBancoAndThrowsNotFoundForMalformedOrUnknownRequest() {
        UUID unknown = UUID.randomUUID();
        when(currentUser.currentRole()).thenReturn(Role.OPERATORE);
        assertThatThrownBy(() -> service.assignToProvider(unknown.toString(), UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.getAssignableProvidersForBanco(unknown.toString()))
                .isInstanceOf(AccessDeniedException.class);

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(unknown)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.assignToProvider("not-a-uuid", UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.assignToProvider(unknown.toString(), UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class);
        verify(requests, never()).save(any());
    }

    @Test
    void cancelAsBancoCancelsInAttesaAndWithdrawsProposedWithoutReleasingSlot() {
        ServiceRequest req = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        Assignment proposed = req.assignTo(UUID.randomUUID(), Instant.now().minusSeconds(60));

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(req.getId())).thenReturn(Optional.of(req));

        service.cancelAsBanco(req.getId().toString());

        assertThat(req.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(proposed.getStatus()).isEqualTo(AssignmentStatus.RITIRATO);
        assertThat(reservations.releasedAssignmentIds).isEmpty();
        verify(requests).save(req);
    }

    @Test
    void cancelAsBancoRejectsTerminalStatesWithoutSavingOrReleasing() {
        ServiceRequest rejected = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        rejected.reject("Motivazione valida", Instant.now().minusSeconds(60));

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(rejected.getId())).thenReturn(Optional.of(rejected));

        assertThatThrownBy(() -> service.cancelAsBanco(rejected.getId().toString()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(rejected.getStatus()).isEqualTo(RequestStatus.RIFIUTATA);
        assertThat(reservations.releasedAssignmentIds).isEmpty();
        verify(requests, never()).save(any());
    }

    private record ReservationCall(UUID recipientId, UUID slotId, UUID assignmentId) {}

    private static final class RecordingReservationService implements AvailabilityReservationService {
        private final List<ReservationCall> reservedCalls = new ArrayList<>();
        private final List<UUID> releasedAssignmentIds = new ArrayList<>();
        private RuntimeException exceptionToThrow;

        @Override
        public void reserve(UUID recipientId, UUID slotId, UUID assignmentId) {
            if (exceptionToThrow != null) {
                throw exceptionToThrow;
            }
            reservedCalls.add(new ReservationCall(recipientId, slotId, assignmentId));
        }

        @Override
        public void release(UUID assignmentId) {
            releasedAssignmentIds.add(assignmentId);
        }
    }

    @Test
    void rejectRequestRejectsInAttesaAndWithdrawsProposedAssignment() {
        ServiceRequest req = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        Assignment proposed = req.assignTo(UUID.randomUUID(), Instant.now().minusSeconds(60));

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(req.getId())).thenReturn(Optional.of(req));

        service.rejectRequest(req.getId().toString(), "  Documentazione ISEE incompleta  ");

        assertThat(req.getStatus()).isEqualTo(RequestStatus.RIFIUTATA);
        assertThat(req.getRejectionReason()).isEqualTo("Documentazione ISEE incompleta");
        assertThat(proposed.getStatus()).isEqualTo(AssignmentStatus.RITIRATO);
        assertThat(reservations.releasedAssignmentIds).isEmpty();
        verify(requests).save(req);
    }

    @Test
    void rejectRequestRejectsNonPendingStatesWithoutSaving() {
        ServiceRequest scheduled = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));
        Assignment accepted = scheduled.assignTo(UUID.randomUUID(), Instant.now().minusSeconds(60));
        scheduled.acceptAssignment(accepted.getId(),
                AppointmentDetails.remote(LocalDate.now().plusDays(3), LocalTime.of(10, 0), LocalTime.of(11, 0), "https://meet.test/1"),
                Instant.now().minusSeconds(30));

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(scheduled.getId())).thenReturn(Optional.of(scheduled));

        assertThatThrownBy(() -> service.rejectRequest(scheduled.getId().toString(), "Motivo valido"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(scheduled.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        verify(requests, never()).save(any());
    }

    @Test
    void rejectRequestRejectsBlankReasonWithoutSaving() {
        ServiceRequest req = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null,
                Instant.now().minusSeconds(120));

        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.findById(req.getId())).thenReturn(Optional.of(req));

        assertThatThrownBy(() -> service.rejectRequest(req.getId().toString(), "   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("La motivazione del rifiuto è obbligatoria");
        assertThat(req.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        verify(requests, never()).save(any());
    }

    @Test
    void rejectRequestRequiresBancoRole() {
        when(currentUser.currentRole()).thenReturn(Role.OPT);

        assertThatThrownBy(() -> service.rejectRequest(UUID.randomUUID().toString(), "Motivo"))
                .isInstanceOf(AccessDeniedException.class);
        verify(requests, never()).save(any());
    }

    @Test
    void rejectRequestThrowsNotFoundForMissingOrMalformedId() {
        UUID missingId = UUID.randomUUID();
        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(currentUser.currentUserId()).thenReturn(UUID.randomUUID());
        when(requests.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rejectRequest("bad-id", "Motivo"))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.rejectRequest(missingId.toString(), "Motivo"))
                .isInstanceOf(NotFoundException.class);
        verify(requests, never()).save(any());
    }
}
