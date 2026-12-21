package it.unina.picus.requests.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServiceRequestTest {

    private static final UUID REQUESTER = UUID.randomUUID();
    private static final UUID MEASURE = UUID.randomUUID();
    private static final UUID PROVIDER_1 = UUID.randomUUID();
    private static final UUID PROVIDER_2 = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-11-25T10:00:00Z");

    @Test
    void submitCreatesInAttesaAndInitializedSeenTimestamp() {
        ServiceRequest req = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.NUCLEO, 4, T0);

        assertThat(req.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(req.getBeneficiaryType()).isEqualTo(BeneficiaryType.NUCLEO);
        assertThat(req.getHouseholdSize()).isEqualTo(4);
        assertThat(req.getCreatedAt()).isEqualTo(T0);
        assertThat(req.getLastStatusChangeAt()).isEqualTo(T0);
        assertThat(req.getRequesterSeenAt()).isEqualTo(T0);
        assertThat(req.hasUnseenUpdate()).isFalse();
        assertThat(req.getAssignments()).isEmpty();
    }

    @Test
    void personaClearsHouseholdSizeAndInvalidNucleoSizeIsRejected() {
        ServiceRequest persona = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, 5, T0);
        assertThat(persona.getHouseholdSize()).isNull();

        assertThatThrownBy(() -> ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.NUCLEO, 0, T0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void assignAndDeclineDoNotAlterPublicStatusOrLastStatusChangeAt() {
        ServiceRequest req = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, T0);

        Instant t1 = T0.plusSeconds(60);
        Assignment first = req.assignTo(PROVIDER_1, t1);
        assertThat(first.getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);
        assertThat(req.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(req.getLastStatusChangeAt()).isEqualTo(T0);
        assertThat(req.hasUnseenUpdate()).isFalse();

        // Non più di un incarico attivo (PROPOSTO o ACCETTATO) alla volta (ADR-017)
        assertThatThrownBy(() -> req.assignTo(PROVIDER_2, t1.plusSeconds(10)))
                .isInstanceOf(IllegalStateException.class);

        Instant t2 = T0.plusSeconds(120);
        req.declineAssignment(first.getId(), "Sede al completo", t2);
        assertThat(first.getStatus()).isEqualTo(AssignmentStatus.RIFIUTATO);
        assertThat(req.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(req.getLastStatusChangeAt()).isEqualTo(T0);
        assertThat(req.hasUnseenUpdate()).isFalse();

        // Dopo un rifiuto, il Banco può assegnarla a un altro erogatore (o riproporla)
        Assignment second = req.assignTo(PROVIDER_2, T0.plusSeconds(180));
        assertThat(second.getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);
        assertThat(req.getAssignments()).hasSize(2);
    }

    @Test
    void declineAssignmentRequiresReasonAndStoresItForTheBanco() {
        ServiceRequest req = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, T0);
        Assignment first = req.assignTo(PROVIDER_1, T0.plusSeconds(60));

        assertThatThrownBy(() -> req.declineAssignment(first.getId(), "   ", T0.plusSeconds(120)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("motivazione del rifiuto");
        assertThat(first.getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);

        req.declineAssignment(first.getId(), "  Sede al completo  ", T0.plusSeconds(120));
        assertThat(first.getStatus()).isEqualTo(AssignmentStatus.RIFIUTATO);
        assertThat(first.getProviderReason()).isEqualTo("Sede al completo");
    }

    @Test
    void acceptAssignmentMovesRequestToProgrammataAndTriggersUnseenUpdate() {
        ServiceRequest req = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, T0);
        Assignment assignment = req.assignTo(PROVIDER_1, T0.plusSeconds(60));
        AppointmentDetails details = AppointmentDetails.inPerson(
                LocalDate.of(2026, 12, 2), LocalTime.of(9, 0), LocalTime.of(10, 0),
                "Via Roma 10, Aversa", "Dott. Bianchi");

        Instant tAccept = T0.plusSeconds(120);
        req.acceptAssignment(assignment.getId(), details, tAccept);

        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.ACCETTATO);
        assertThat(assignment.getAppointment()).isEqualTo(details);
        assertThat(req.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(req.getLastStatusChangeAt()).isEqualTo(tAccept);
        assertThat(req.hasUnseenUpdate()).isTrue();

        assertThat(req.markSeenByRequester(tAccept.plusSeconds(30))).isTrue();
        assertThat(req.hasUnseenUpdate()).isFalse();
        assertThat(req.markSeenByRequester(tAccept.plusSeconds(60))).isFalse();
    }

    @Test
    void rejectAndCancelWithdrawActiveAssignments() {
        ServiceRequest req1 = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, T0);
        Assignment a1 = req1.assignTo(PROVIDER_1, T0.plusSeconds(10));

        assertThatThrownBy(() -> req1.reject("  ", T0.plusSeconds(20)))
                .isInstanceOf(IllegalArgumentException.class);

        req1.reject("Misura momentaneamente non erogabile sul territorio", T0.plusSeconds(20));
        assertThat(req1.getStatus()).isEqualTo(RequestStatus.RIFIUTATA);
        assertThat(req1.getRejectionReason()).isEqualTo("Misura momentaneamente non erogabile sul territorio");
        assertThat(a1.getStatus()).isEqualTo(AssignmentStatus.RITIRATO);

        ServiceRequest req2 = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, T0);
        Assignment a2 = req2.assignTo(PROVIDER_1, T0.plusSeconds(10));
        req2.acceptAssignment(a2.getId(),
                AppointmentDetails.remote(LocalDate.of(2026, 12, 5), LocalTime.of(15, 0), LocalTime.of(16, 0), "https://meet.example/123"),
                T0.plusSeconds(20));
        req2.cancel(T0.plusSeconds(30));

        assertThat(req2.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(a2.getStatus()).isEqualTo(AssignmentStatus.RITIRATO);
        assertThatThrownBy(() -> req2.complete(T0.plusSeconds(40)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cancelFromInAttesaWithdrawsProposedAssignmentAndRejectsTerminalStates() {
        ServiceRequest inAttesa = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, T0);
        Assignment proposed = inAttesa.assignTo(PROVIDER_1, T0.plusSeconds(10));

        Instant cancelTime = T0.plusSeconds(20);
        inAttesa.cancel(cancelTime);

        assertThat(inAttesa.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(inAttesa.getLastStatusChangeAt()).isEqualTo(cancelTime);
        assertThat(inAttesa.hasUnseenUpdate()).isTrue();
        assertThat(proposed.getStatus()).isEqualTo(AssignmentStatus.RITIRATO);

        assertThatThrownBy(() -> inAttesa.cancel(T0.plusSeconds(30)))
                .isInstanceOf(IllegalStateException.class);

        ServiceRequest rejected = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, T0);
        rejected.reject("Non disponibile", T0.plusSeconds(10));
        assertThatThrownBy(() -> rejected.cancel(T0.plusSeconds(20)))
                .isInstanceOf(IllegalStateException.class);

        ServiceRequest completed = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, T0);
        Assignment a = completed.assignTo(PROVIDER_1, T0.plusSeconds(10));
        completed.acceptAssignment(a.getId(),
                AppointmentDetails.remote(LocalDate.of(2026, 12, 5), LocalTime.of(15, 0), LocalTime.of(16, 0), "https://meet.example/123"),
                T0.plusSeconds(20));
        completed.complete(T0.plusSeconds(30));
        assertThatThrownBy(() -> completed.cancel(T0.plusSeconds(40)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void appointmentDetailsValidatesTimeAndModalityFields() {
        LocalDate date = LocalDate.of(2026, 12, 10);
        assertThatThrownBy(() -> AppointmentDetails.inPerson(
                date, LocalTime.of(11, 0), LocalTime.of(10, 0), "Sede", "Referente"))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> AppointmentDetails.inPerson(
                date, LocalTime.of(9, 0), LocalTime.of(10, 0), " ", "Referente"))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> AppointmentDetails.inPerson(
                date, LocalTime.of(9, 0), LocalTime.of(10, 0), "Sede", " "))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> AppointmentDetails.remote(
                date, LocalTime.of(9, 0), LocalTime.of(10, 0), " "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void isAssignableOnlyWhileInAttesaWithoutActiveAssignment() {
        ServiceRequest req = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, T0);
        assertThat(req.isAssignable()).isTrue();

        Assignment first = req.assignTo(PROVIDER_1, T0.plusSeconds(60));
        assertThat(req.isAssignable()).isFalse();

        req.declineAssignment(first.getId(), "Sede al completo", T0.plusSeconds(120));
        assertThat(req.isAssignable()).isTrue();

        req.reject("Fuori ambito", T0.plusSeconds(180));
        assertThat(req.isAssignable()).isFalse();
    }

    @Test
    void submitTrimsOptionalDetailsAndRejectsOversizedDetails() {
        ServiceRequest withDetails = ServiceRequest.submit(
                REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, "  Disponibilità pomeridiana  ", T0);
        assertThat(withDetails.getDetails()).isEqualTo("Disponibilità pomeridiana");

        ServiceRequest blankDetails = ServiceRequest.submit(
                REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, "   ", T0);
        assertThat(blankDetails.getDetails()).isNull();

        assertThatThrownBy(() -> ServiceRequest.submit(
                REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, "a".repeat(1001), T0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
