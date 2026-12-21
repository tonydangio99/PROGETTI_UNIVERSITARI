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
 * US#90 e US#93 (ADR-032): rinuncia dell'erogatore a un incarico accettato.
 * L'appuntamento è l'11/12/2026 dalle 10:00 alle 11:00 (ora di Roma).
 */
class ServiceRequestRenounceTest {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final Instant SUBMITTED = Instant.parse("2026-12-09T08:00:00Z");
    /** 10/12/2026 alle 10:00 ora di Roma: il giorno prima dell'appuntamento. */
    private static final Instant DAY_BEFORE = Instant.parse("2026-12-10T09:00:00Z");
    /** 11/12/2026 alle 10:00 ora di Roma: l'appuntamento inizia ora. */
    private static final Instant APPOINTMENT_START = Instant.parse("2026-12-11T09:00:00Z");
    /** 11/12/2026 alle 10:30 ora di Roma: appuntamento in corso. */
    private static final Instant DURING_APPOINTMENT = Instant.parse("2026-12-11T09:30:00Z");

    private final UUID providerId = UUID.randomUUID();
    private ServiceRequest request;
    private Assignment assignment;

    @BeforeEach
    void acceptedRequest() {
        request = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null, SUBMITTED);
        assignment = request.assignTo(providerId, SUBMITTED.plusSeconds(60));
        request.acceptAssignment(assignment.getId(),
                AppointmentDetails.inPerson(LocalDate.of(2026, 12, 11), LocalTime.of(10, 0), LocalTime.of(11, 0),
                        "Via Roma 1, Napoli", "Dott. Rossi"),
                SUBMITTED.plusSeconds(120));
    }

    private Assignment current() {
        return request.findAssignment(assignment.getId()).orElseThrow();
    }

    @Test
    void renounceBeforeAppointmentPutsRequestBackInAttesa() {
        request.renounceAssignment(assignment.getId(), "  Imprevisto organizzativo  ", DAY_BEFORE, ROME);

        assertThat(current().getStatus()).isEqualTo(AssignmentStatus.RINUNCIATO);
        assertThat(current().getProviderReason()).isEqualTo("Imprevisto organizzativo");
        assertThat(current().getClosedAt()).isEqualTo(DAY_BEFORE);
        assertThat(current().isActive()).isFalse();
        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(request.getLastStatusChangeAt()).isEqualTo(DAY_BEFORE);
        assertThat(request.acceptedAppointment()).isEmpty();
        assertThat(request.isAwaitingReassignmentAfterRenounce()).isTrue();
    }

    @Test
    void afterRenounceTheBancoCanAssignTheRequestToAnotherProvider() {
        request.renounceAssignment(assignment.getId(), "Imprevisto", DAY_BEFORE, ROME);

        assertThat(request.isAssignable()).isTrue();
        Assignment second = request.assignTo(UUID.randomUUID(), DAY_BEFORE.plusSeconds(60));

        assertThat(second.getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);
        assertThat(request.getAssignments()).hasSize(2);
        assertThat(request.isAwaitingReassignmentAfterRenounce()).isFalse();
    }

    @Test
    void blankReasonIsRejectedAndNothingChanges() {
        assertThatThrownBy(() -> request.renounceAssignment(assignment.getId(), "   ", DAY_BEFORE, ROME))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("motivazione");
        assertThatThrownBy(() -> request.renounceAssignment(assignment.getId(), null, DAY_BEFORE, ROME))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(current().getStatus()).isEqualTo(AssignmentStatus.ACCETTATO);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
    }

    @Test
    void reasonLongerThan255CharactersIsRejected() {
        assertThatThrownBy(() -> request.renounceAssignment(assignment.getId(), "x".repeat(256), DAY_BEFORE, ROME))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("255");
    }

    @Test
    void renounceIsNotPossibleOnceTheAppointmentHasStarted() {
        assertThat(current().isRenounceableAt(DAY_BEFORE, ROME)).isTrue();
        assertThat(current().isRenounceableAt(APPOINTMENT_START, ROME)).isFalse();
        assertThat(current().isRenounceableAt(DURING_APPOINTMENT, ROME)).isFalse();

        assertThatThrownBy(() -> request.renounceAssignment(assignment.getId(), "Imprevisto", DURING_APPOINTMENT, ROME))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("già iniziato");
        assertThat(request.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
    }

    @Test
    void aProposedAssignmentCannotBeRenounced() {
        ServiceRequest waiting = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null, SUBMITTED);
        Assignment proposed = waiting.assignTo(providerId, SUBMITTED.plusSeconds(60));

        assertThat(proposed.isRenounceableAt(DAY_BEFORE, ROME)).isFalse();
        assertThatThrownBy(() -> waiting.renounceAssignment(proposed.getId(), "Imprevisto", DAY_BEFORE, ROME))
                .isInstanceOf(IllegalStateException.class);
        assertThat(proposed.getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);
    }

    @Test
    void cancelledRequestCannotBeRenounced() {
        request.cancel(DAY_BEFORE);

        assertThatThrownBy(() -> request.renounceAssignment(assignment.getId(), "Imprevisto", DAY_BEFORE, ROME))
                .isInstanceOf(IllegalStateException.class);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
    }

    @Test
    void completedRequestCannotBeRenounced() {
        request.complete(DAY_BEFORE);

        assertThatThrownBy(() -> request.renounceAssignment(assignment.getId(), "Imprevisto", DAY_BEFORE, ROME))
                .isInstanceOf(IllegalStateException.class);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.COMPLETATA);
    }
}
