package it.unina.picus.requests.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * US#93 (ADR-032): riassegnazione dopo il rifiuto o la rinuncia dell'erogatore.
 * Se invece annulla il Banco o l'OPT richiedente, l'incarico attivo viene ritirato e la richiesta
 * resta annullata, senza possibilità di riassegnarla.
 */
class ServiceRequestReassignmentTest {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final Instant T0 = Instant.parse("2026-12-09T08:00:00Z");
    /** 10/12/2026: il giorno prima dell'appuntamento dell'11/12. */
    private static final Instant DAY_BEFORE = Instant.parse("2026-12-10T09:00:00Z");

    private final UUID firstProvider = UUID.randomUUID();
    private final UUID secondProvider = UUID.randomUUID();
    private ServiceRequest request;

    @BeforeEach
    void newRequest() {
        request = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null, T0);
    }

    private Assignment accepted(UUID providerId) {
        Assignment assignment = request.assignTo(providerId, T0.plusSeconds(60));
        request.acceptAssignment(assignment.getId(),
                AppointmentDetails.inPerson(LocalDate.of(2026, 12, 11), LocalTime.of(10, 0), LocalTime.of(11, 0),
                        "Via Roma 1, Napoli", "Dott. Rossi"),
                T0.plusSeconds(120));
        return assignment;
    }

    @Test
    void aNewRequestIsToAssignNotToReassign() {
        assertThat(request.isAssignable()).isTrue();
        assertThat(request.isAwaitingReassignment()).isFalse();
    }

    @Test
    void afterTheProviderDeclinesTheRequestWaitsForANewProvider() {
        Assignment first = request.assignTo(firstProvider, T0.plusSeconds(60));
        request.declineAssignment(first.getId(), "Sede al completo", T0.plusSeconds(120));

        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(request.isAwaitingReassignment()).isTrue();

        Assignment second = request.assignTo(secondProvider, T0.plusSeconds(180));

        assertThat(second.getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);
        assertThat(request.getAssignments()).extracting(Assignment::getStatus)
                .containsExactly(AssignmentStatus.RIFIUTATO, AssignmentStatus.PROPOSTO);
        assertThat(request.isAwaitingReassignment()).isFalse();
    }

    @Test
    void afterTheProviderRenouncesTheRequestWaitsForANewProvider() {
        Assignment first = accepted(firstProvider);
        request.renounceAssignment(first.getId(), "Imprevisto", DAY_BEFORE, ROME);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(request.isAwaitingReassignment()).isTrue();

        request.assignTo(secondProvider, DAY_BEFORE.plusSeconds(60));

        assertThat(request.getAssignments()).extracting(Assignment::getStatus)
                .containsExactly(AssignmentStatus.RINUNCIATO, AssignmentStatus.PROPOSTO);
        assertThat(request.isAwaitingReassignment()).isFalse();
    }

    @Test
    void cancellingWhileProposedWithdrawsTheAssignmentAndBlocksReassignment() {
        Assignment first = request.assignTo(firstProvider, T0.plusSeconds(60));

        request.cancel(T0.plusSeconds(120));

        assertThat(request.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(request.findAssignment(first.getId()).orElseThrow().getStatus()).isEqualTo(AssignmentStatus.RITIRATO);
        assertThat(request.isAssignable()).isFalse();
        assertThat(request.isAwaitingReassignment()).isFalse();
        assertThatThrownBy(() -> request.assignTo(secondProvider, T0.plusSeconds(180)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(request.getAssignments()).hasSize(1);
    }

    @Test
    void cancellingAnAcceptedRequestWithdrawsTheAssignmentAndBlocksReassignment() {
        Assignment first = accepted(firstProvider);

        request.cancel(DAY_BEFORE);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(request.findAssignment(first.getId()).orElseThrow().getStatus()).isEqualTo(AssignmentStatus.RITIRATO);
        assertThat(request.isAwaitingReassignment()).isFalse();
        assertThatThrownBy(() -> request.assignTo(secondProvider, DAY_BEFORE.plusSeconds(60)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aRequestCancelledAfterADeclineIsNotReassignable() {
        Assignment first = request.assignTo(firstProvider, T0.plusSeconds(60));
        request.declineAssignment(first.getId(), "Sede al completo", T0.plusSeconds(120));

        request.cancel(T0.plusSeconds(180));

        assertThat(request.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(request.isAwaitingReassignment()).isFalse();
    }
}
