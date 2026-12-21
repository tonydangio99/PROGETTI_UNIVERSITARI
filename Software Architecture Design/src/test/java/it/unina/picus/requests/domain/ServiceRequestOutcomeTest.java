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
 * US#92 (ADR-032): dopo la fine dell'appuntamento l'erogatore registra l'esito ("Erogata" o "Non erogata",
 * con motivazione obbligatoria se non erogata) e la richiesta diventa "Completata".
 * Esempio della issue: appuntamento il 10/12/2026 dalle 10:00 alle 11:00, esito registrato alle 11:30.
 */
class ServiceRequestOutcomeTest {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final Instant T0 = Instant.parse("2026-12-08T08:00:00Z");
    /** 10/12/2026 ore 10:30 a Roma: appuntamento in corso. */
    private static final Instant DURING = Instant.parse("2026-12-10T09:30:00Z");
    /** 10/12/2026 ore 11:00 a Roma: fine esatta dell'appuntamento. */
    private static final Instant END = Instant.parse("2026-12-10T10:00:00Z");
    /** 10/12/2026 ore 11:30 a Roma. */
    private static final Instant AFTER = Instant.parse("2026-12-10T10:30:00Z");

    private ServiceRequest request;
    private Assignment assignment;
    private final UUID suggestedMeasure = UUID.randomUUID();

    @BeforeEach
    void acceptedRequest() {
        request = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null, T0);
        assignment = request.assignTo(UUID.randomUUID(), T0.plusSeconds(60));
        request.acceptAssignment(assignment.getId(),
                AppointmentDetails.inPerson(LocalDate.of(2026, 12, 10), LocalTime.of(10, 0), LocalTime.of(11, 0),
                        "Via Roma 1, Napoli", "Dott. Rossi"),
                T0.plusSeconds(120));
    }

    @Test
    void issueExampleDeliveredAfterTheEndCompletesTheRequest() {
        request.recordOutcome(assignment.getId(), AssignmentStatus.EROGATA, null, null, AFTER, ROME);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.COMPLETATA);
        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.EROGATA);
        assertThat(assignment.getClosedAt()).isEqualTo(AFTER);
        assertThat(assignment.getProviderReason()).isNull();
        assertThat(request.getLastStatusChangeAt()).isEqualTo(AFTER);
        assertThat(request.hasUnseenUpdate()).isTrue();
        assertThat(request.completedAssignment()).contains(assignment);
    }

    @Test
    void notDeliveredWithReasonAndSuggestedMeasure() {
        request.recordOutcome(assignment.getId(), AssignmentStatus.NON_EROGATA,
                "  Il beneficiario non si è presentato  ", suggestedMeasure, AFTER, ROME);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.COMPLETATA);
        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.NON_EROGATA);
        assertThat(assignment.getProviderReason()).isEqualTo("Il beneficiario non si è presentato");
        assertThat(assignment.getSuggestedMeasureId()).isEqualTo(suggestedMeasure);
    }

    @Test
    void deliveredIgnoresAnyReasonButKeepsTheSuggestedMeasure() {
        request.recordOutcome(assignment.getId(), AssignmentStatus.EROGATA, "nota", suggestedMeasure, AFTER, ROME);

        assertThat(assignment.getProviderReason()).isNull();
        assertThat(assignment.getSuggestedMeasureId()).isEqualTo(suggestedMeasure);
    }

    @Test
    void notDeliveredRequiresAReason() {
        assertThatThrownBy(() -> request.recordOutcome(assignment.getId(), AssignmentStatus.NON_EROGATA, "   ", null, AFTER, ROME))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("obbligatoria");
        assertThatThrownBy(() -> request.recordOutcome(assignment.getId(), AssignmentStatus.NON_EROGATA, null, null, AFTER, ROME))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.ACCETTATO);
    }

    @Test
    void reasonLongerThan255CharactersIsRejected() {
        assertThatThrownBy(() -> request.recordOutcome(assignment.getId(), AssignmentStatus.NON_EROGATA,
                "x".repeat(Assignment.MAX_REASON_LENGTH + 1), null, AFTER, ROME))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyEROGATAorNON_EROGATAareValidOutcomes() {
        assertThatThrownBy(() -> request.recordOutcome(assignment.getId(), AssignmentStatus.ACCETTATO, null, null, AFTER, ROME))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> request.recordOutcome(assignment.getId(), null, null, null, AFTER, ROME))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void beforeTheEndTheOutcomeCannotBeRecorded() {
        assertThat(assignment.isOutcomeRecordableAt(DURING, ROME)).isFalse();
        assertThat(assignment.isAwaitingOutcomeAt(DURING, ROME)).isTrue();

        assertThatThrownBy(() -> request.recordOutcome(assignment.getId(), AssignmentStatus.EROGATA, null, null, DURING, ROME))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dopo la fine");

        assertThat(request.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.ACCETTATO);
    }

    @Test
    void exactlyAtTheEndTheOutcomeCanBeRecorded() {
        assertThat(assignment.isOutcomeRecordableAt(END, ROME)).isTrue();
        assertThat(assignment.isAwaitingOutcomeAt(END, ROME)).isFalse();

        request.recordOutcome(assignment.getId(), AssignmentStatus.EROGATA, null, null, END, ROME);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.COMPLETATA);
    }

    @Test
    void theOutcomeIsRecordedOnlyOnce() {
        request.recordOutcome(assignment.getId(), AssignmentStatus.EROGATA, null, null, AFTER, ROME);

        assertThatThrownBy(() -> request.recordOutcome(assignment.getId(), AssignmentStatus.NON_EROGATA, "ripensamento", null, AFTER, ROME))
                .isInstanceOf(IllegalStateException.class);
        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.EROGATA);
        assertThat(assignment.isOutcomeRecordableAt(AFTER, ROME)).isFalse();
    }

    @Test
    void aProposedAssignmentHasNoOutcome() {
        ServiceRequest proposed = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null, T0);
        Assignment open = proposed.assignTo(UUID.randomUUID(), T0.plusSeconds(60));

        assertThat(open.isOutcomeRecordableAt(AFTER, ROME)).isFalse();
        assertThat(open.isAwaitingOutcomeAt(AFTER, ROME)).isFalse();
        assertThatThrownBy(() -> proposed.recordOutcome(open.getId(), AssignmentStatus.EROGATA, null, null, AFTER, ROME))
                .isInstanceOf(IllegalStateException.class);
        assertThat(proposed.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
    }

    @Test
    void aCancelledRequestHasNoOutcome() {
        request.cancel(T0.plusSeconds(180));

        assertThatThrownBy(() -> request.recordOutcome(assignment.getId(), AssignmentStatus.EROGATA, null, null, AFTER, ROME))
                .isInstanceOf(IllegalStateException.class);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
    }
}
