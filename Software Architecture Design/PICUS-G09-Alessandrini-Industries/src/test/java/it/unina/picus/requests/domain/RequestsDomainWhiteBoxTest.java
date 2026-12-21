package it.unina.picus.requests.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Test white-box del dominio requests ({@link ServiceRequest}, {@link Assignment}, {@link AppointmentDetails}).
 * I casi sono scelti dai rami che il report JaCoCo dei soli test di dominio segnava come non coperti
 * dopo l'arrivo di US#68, US#90, US#92, US#93 e ADR-035: controlli sullo stato della richiesta,
 * controlli sullo stato dell'incarico, incarichi senza appuntamento, timeout non valido, campi nulli.
 *
 * <p>I controlli sullo stato dell'incarico ({@code accept}, {@code decline}, {@code renounce},
 * {@code recordOutcome}) sembrano irraggiungibili dall'aggregato, perché la richiesta controlla prima
 * il proprio stato. Si raggiungono invece passando l'id di un incarico vecchio della stessa richiesta:
 * dopo un rifiuto la richiesta ha due incarichi, e il primo è ancora lì.
 */
class RequestsDomainWhiteBoxTest {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final UUID REQUESTER = UUID.randomUUID();
    private static final UUID MEASURE = UUID.randomUUID();
    private static final UUID FIRST_PROVIDER = UUID.randomUUID();
    private static final UUID SECOND_PROVIDER = UUID.randomUUID();
    /** 08/12/2026 ore 9:00 a Roma. */
    private static final Instant T0 = Instant.parse("2026-12-08T08:00:00Z");
    private static final LocalDate APPOINTMENT_DAY = LocalDate.of(2026, 12, 20);
    /** 20/12/2026 ore 11:30 a Roma: l'appuntamento (10:00-11:00) è finito. */
    private static final Instant AFTER_APPOINTMENT = Instant.parse("2026-12-20T10:30:00Z");

    private Assignment first;
    private Assignment second;

    private static AppointmentDetails appointment() {
        return AppointmentDetails.inPerson(APPOINTMENT_DAY, LocalTime.of(10, 0), LocalTime.of(11, 0),
                "Via Roma 1, Napoli", "Dott. Rossi");
    }

    private static ServiceRequest newRequest() {
        return ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, T0);
    }

    /** Richiesta in attesa: il primo erogatore ha rifiutato, il secondo ha una proposta aperta. */
    private ServiceRequest declinedThenProposed() {
        ServiceRequest request = newRequest();
        first = request.assignTo(FIRST_PROVIDER, T0.plusSeconds(60));
        request.declineAssignment(first.getId(), "Sede al completo", T0.plusSeconds(120));
        second = request.assignTo(SECOND_PROVIDER, T0.plusSeconds(180));
        return request;
    }

    /** Come {@link #declinedThenProposed()}, ma il secondo erogatore ha accettato: richiesta programmata. */
    private ServiceRequest declinedThenAccepted() {
        ServiceRequest request = declinedThenProposed();
        request.acceptAssignment(second.getId(), appointment(), T0.plusSeconds(240));
        return request;
    }

    // ---------------------------------------------------------------------------------------
    // Ricostruzione dal database
    // ---------------------------------------------------------------------------------------

    /** Costruttore senza dettagli e lista incarichi nulla: ramo "assignments == null" del costruttore. */
    @Test
    void reconstitutedRequestWithoutDetailsAndNullAssignmentsHasNoAssignments() {
        ServiceRequest request = new ServiceRequest(UUID.randomUUID(), REQUESTER, MEASURE, BeneficiaryType.PERSONA,
                null, RequestStatus.IN_ATTESA, null, T0, T0, T0, T0, null, 0L);

        assertThat(request.getDetails()).isNull();
        assertThat(request.getAssignments()).isEmpty();
        assertThat(request.isAssignable()).isTrue();
    }

    // ---------------------------------------------------------------------------------------
    // Controlli sullo stato della richiesta (ramo "richiesta non più in attesa")
    // ---------------------------------------------------------------------------------------

    /** acceptAssignment: la richiesta annullata mentre la proposta era aperta non si può più accettare. */
    @Test
    void anAssignmentOfACancelledRequestCannotBeAccepted() {
        ServiceRequest request = newRequest();
        Assignment proposed = request.assignTo(FIRST_PROVIDER, T0.plusSeconds(60));
        request.cancel(T0.plusSeconds(120));

        assertThatThrownBy(() -> request.acceptAssignment(proposed.getId(), appointment(), T0.plusSeconds(180)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("non è più in attesa");
        assertThat(request.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(proposed.getStatus()).isEqualTo(AssignmentStatus.RITIRATO);
    }

    /** declineAssignment: dopo l'accettazione l'erogatore non può più rifiutare (deve rinunciare, US#90). */
    @Test
    void anAcceptedAssignmentCannotBeDeclined() {
        ServiceRequest request = declinedThenAccepted();

        assertThatThrownBy(() -> request.declineAssignment(second.getId(), "Ci ho ripensato", T0.plusSeconds(300)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("non è più in attesa");
        assertThat(second.getStatus()).isEqualTo(AssignmentStatus.ACCETTATO);
    }

    /** expireAssignment: una richiesta programmata non ha proposte che possano scadere (ADR-035). */
    @Test
    void aProgrammedRequestHasNoAssignmentToExpire() {
        ServiceRequest request = declinedThenAccepted();

        assertThatThrownBy(() -> request.expireAssignment(second.getId(), "Nessuna risposta", T0.plusSeconds(300)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Solo le richieste in attesa");
        assertThat(request.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
    }

    /** reject: motivazione nulla (primo operando di "reason == null || reason.isBlank()"). */
    @Test
    void aNullRejectionReasonIsRefused() {
        ServiceRequest request = newRequest();

        assertThatThrownBy(() -> request.reject(null, T0.plusSeconds(60)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("motivazione");
        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
    }

    /** reject: il Banco non può rifiutare una richiesta già programmata. */
    @Test
    void aProgrammedRequestCannotBeRejected() {
        ServiceRequest request = declinedThenAccepted();

        assertThatThrownBy(() -> request.reject("Fuori ambito", T0.plusSeconds(300)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Solo le richieste in attesa");
        assertThat(request.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(request.getRejectionReason()).isNull();
    }

    // ---------------------------------------------------------------------------------------
    // Controlli sullo stato dell'incarico, raggiunti con l'incarico vecchio della richiesta
    // ---------------------------------------------------------------------------------------

    /** Assignment.accept: l'incarico già rifiutato non si può accettare, anche se la richiesta è in attesa. */
    @Test
    void theOldDeclinedAssignmentCannotBeAccepted() {
        ServiceRequest request = declinedThenProposed();

        assertThatThrownBy(() -> request.acceptAssignment(first.getId(), appointment(), T0.plusSeconds(240)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Solo un incarico proposto può essere accettato");
        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(first.getStatus()).isEqualTo(AssignmentStatus.RIFIUTATO);
        assertThat(second.getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);
    }

    /** Assignment.decline: l'incarico già rifiutato non si rifiuta una seconda volta. */
    @Test
    void theOldDeclinedAssignmentCannotBeDeclinedAgain() {
        ServiceRequest request = declinedThenProposed();

        assertThatThrownBy(() -> request.declineAssignment(first.getId(), "Di nuovo no", T0.plusSeconds(240)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Solo un incarico proposto può essere rifiutato");
        assertThat(first.getProviderReason()).isEqualTo("Sede al completo");
    }

    /** Assignment.renounce: la richiesta è programmata, ma l'incarico indicato è quello rifiutato. */
    @Test
    void renouncingTheOldDeclinedAssignmentIsRefused() {
        ServiceRequest request = declinedThenAccepted();

        assertThatThrownBy(() -> request.renounceAssignment(first.getId(), "Imprevisto", T0.plusSeconds(300), ROME))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Si può rinunciare solo a un incarico accettato");
        assertThat(request.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(second.getStatus()).isEqualTo(AssignmentStatus.ACCETTATO);
    }

    /** Assignment.recordOutcome: l'esito si registra sull'incarico accettato, non su quello rifiutato. */
    @Test
    void theOutcomeCannotBeRecordedOnTheOldDeclinedAssignment() {
        ServiceRequest request = declinedThenAccepted();

        assertThatThrownBy(() -> request.recordOutcome(first.getId(), AssignmentStatus.EROGATA, null, null,
                AFTER_APPOINTMENT, ROME))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("solo di un incarico accettato");
        assertThat(request.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(request.completedAssignment()).isEmpty();
    }

    /**
     * Assignment.withdraw: ramo "incarico non attivo". Dall'aggregato non si raggiunge, perché
     * {@code reject} e {@code cancel} ritirano solo gli incarichi attivi: si chiama il metodo
     * (visibile nel package) su un incarico rifiutato.
     */
    @Test
    void aDeclinedAssignmentCannotBeWithdrawn() {
        Assignment declined = new Assignment(UUID.randomUUID(), FIRST_PROVIDER, AssignmentStatus.RIFIUTATO, null,
                T0, T0.plusSeconds(60), "Sede al completo", T0.plusSeconds(60));

        assertThatThrownBy(() -> declined.withdraw(T0.plusSeconds(120)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Solo un incarico attivo");
        assertThat(declined.getStatus()).isEqualTo(AssignmentStatus.RIFIUTATO);
        assertThat(declined.getRespondedAt()).isEqualTo(T0.plusSeconds(60));
    }

    // ---------------------------------------------------------------------------------------
    // Incarico senza appuntamento e timeout non valido
    // ---------------------------------------------------------------------------------------

    /**
     * Ramo "appointment == null" di appointmentEndedAt e appointmentNotStartedAt: un incarico accettato
     * ricostruito senza appuntamento non permette né l'esito né la rinuncia.
     * Uccide anche i due mutanti "return true" su quel ramo, che il primo run segnava senza copertura.
     */
    @Test
    void anAcceptedAssignmentWithoutAppointmentAllowsNeitherOutcomeNorRenounce() {
        Assignment noAppointment = new Assignment(UUID.randomUUID(), FIRST_PROVIDER, AssignmentStatus.ACCETTATO,
                null, T0, T0.plusSeconds(60));

        assertThat(noAppointment.isOutcomeRecordableAt(AFTER_APPOINTMENT, ROME)).isFalse();
        assertThat(noAppointment.isRenounceableAt(T0.plusSeconds(120), ROME)).isFalse();
    }

    /** isExpiredAt: ramo "timeout zero o negativo" (configurazione errata di ADR-035). */
    @Test
    void aZeroOrNegativeTimeoutIsRefused() {
        Assignment proposed = newRequest().assignTo(FIRST_PROVIDER, T0);

        assertThatThrownBy(() -> proposed.isExpiredAt(T0.plusSeconds(60), Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positivo");
        assertThatThrownBy(() -> proposed.isExpiredAt(T0.plusSeconds(60), Duration.ofHours(-1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positivo");
    }

    // ---------------------------------------------------------------------------------------
    // Altri rami delle condizioni composte
    // ---------------------------------------------------------------------------------------

    /** isAwaitingReassignmentAfterRenounce: ramo "richiesta non in attesa" (rinuncia, poi annullamento). */
    @Test
    void aRequestCancelledAfterARenounceIsNotWaitingForReassignment() {
        ServiceRequest request = newRequest();
        Assignment accepted = request.assignTo(FIRST_PROVIDER, T0.plusSeconds(60));
        request.acceptAssignment(accepted.getId(), appointment(), T0.plusSeconds(120));
        request.renounceAssignment(accepted.getId(), "Imprevisto", T0.plusSeconds(180), ROME);
        request.cancel(T0.plusSeconds(240));

        assertThat(request.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(request.isAwaitingReassignmentAfterRenounce()).isFalse();
        assertThat(request.isAwaitingReassignment()).isFalse();
    }

    /** normalizeHouseholdSize: nucleo familiare senza numero di componenti (ramo "size == null"). */
    @Test
    void aHouseholdWithoutSizeIsAccepted() {
        ServiceRequest request = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.NUCLEO, null, T0);

        assertThat(request.getHouseholdSize()).isNull();
    }

    /** AppointmentDetails: ramo "campo nullo" (i test esistenti provavano solo il campo vuoto). */
    @Test
    void nullAppointmentFieldsAreRefusedLikeBlankOnes() {
        LocalTime start = LocalTime.of(10, 0);
        LocalTime end = LocalTime.of(11, 0);

        assertThatThrownBy(() -> AppointmentDetails.inPerson(APPOINTMENT_DAY, start, end, null, "Dott. Rossi"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("luogo");
        assertThatThrownBy(() -> AppointmentDetails.inPerson(APPOINTMENT_DAY, start, end, "Via Roma 1", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("referente");
        assertThatThrownBy(() -> AppointmentDetails.remote(APPOINTMENT_DAY, start, end, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("videochiamata");
    }
}
