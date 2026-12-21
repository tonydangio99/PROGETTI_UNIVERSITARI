package it.unina.picus.requests.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Test scritti per uccidere i mutanti che il primo run di PIT su {@code it.unina.picus.requests.domain}
 * ha lasciato vivi (SURVIVED) o non ha raggiunto (NO_COVERAGE). Ogni test indica il mutante che colpisce.
 *
 * <p>I due mutanti "return true" sul ramo "appuntamento assente" di {@code appointmentEndedAt} e
 * {@code appointmentNotStartedAt} sono uccisi da {@link RequestsDomainWhiteBoxTest}.
 * Il mutante senza copertura su {@code Assignment.requireReason(String)} non ha un test: quel metodo
 * privato non era chiamato da nessuna parte (codice morto) ed è stato rimosso.
 */
class RequestsDomainMutationTest {

    private static final UUID REQUESTER = UUID.randomUUID();
    private static final UUID MEASURE = UUID.randomUUID();
    private static final UUID FIRST_PROVIDER = UUID.randomUUID();
    private static final UUID SECOND_PROVIDER = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-12-08T08:00:00Z");

    private static AppointmentDetails appointment() {
        return AppointmentDetails.inPerson(LocalDate.of(2026, 12, 20), LocalTime.of(10, 0), LocalTime.of(11, 0),
                "Via Roma 1, Napoli", "Dott. Rossi");
    }

    private static ServiceRequest newRequest() {
        return ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null, T0);
    }

    // ---------------------------------------------------------------------------------------
    // Valori al limite (ConditionalsBoundaryMutator, SURVIVED)
    // ---------------------------------------------------------------------------------------

    /**
     * Mutante: in {@code Assignment.requireReason} "{@code length > 255}" diventa "{@code length >= 255}".
     * È sopravvissuto perché i test provavano solo 256 caratteri (rifiutati): una motivazione di
     * esattamente 255 caratteri, lunga quanto la colonna del database, deve essere accettata.
     */
    @Test
    void aReasonOfExactly255CharactersIsAccepted() {
        ServiceRequest request = newRequest();
        Assignment proposed = request.assignTo(FIRST_PROVIDER, T0.plusSeconds(60));
        String reason = "x".repeat(Assignment.MAX_REASON_LENGTH);

        request.declineAssignment(proposed.getId(), reason, T0.plusSeconds(120));

        assertThat(proposed.getProviderReason()).hasSize(255);
    }

    /**
     * Mutante: in {@code ServiceRequest.normalizeDetails} "{@code length > 1000}" diventa "{@code >= 1000}".
     * I test provavano solo 1001 caratteri: 1000 caratteri sono il massimo consentito.
     */
    @Test
    void detailsOfExactly1000CharactersAreAccepted() {
        ServiceRequest request = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.PERSONA, null,
                "d".repeat(1000), T0);

        assertThat(request.getDetails()).hasSize(1000);
    }

    /**
     * Mutante: in {@code ServiceRequest.normalizeHouseholdSize} "{@code size < 1}" diventa "{@code size <= 1}".
     * I test provavano 0 (rifiutato) e 4: un nucleo di una sola persona è il minimo valido.
     */
    @Test
    void aHouseholdOfOnePersonIsAccepted() {
        ServiceRequest request = ServiceRequest.submit(REQUESTER, MEASURE, BeneficiaryType.NUCLEO, 1, T0);

        assertThat(request.getHouseholdSize()).isEqualTo(1);
    }

    // ---------------------------------------------------------------------------------------
    // Ricostruzione dal database
    // ---------------------------------------------------------------------------------------

    /**
     * Mutanti:
     * <ul>
     *   <li>nel costruttore di {@code ServiceRequest} la condizione "{@code assignments != null}" negata
     *       (SURVIVED): la richiesta ricostruita perderebbe tutti i suoi incarichi;</li>
     *   <li>"return null" su {@code getId}, {@code getRequesterId}, {@code getMeasureId}, {@code getUpdatedAt},
     *       "return 0L" su {@code getVersion} e "return null" su {@code Assignment.getProviderId},
     *       {@code getProposedAt}, {@code getRespondedAt} (NO_COVERAGE): nessun test di dominio li leggeva.</li>
     * </ul>
     * I test di dominio creano le richieste solo con {@code submit}; la persistenza usa il costruttore.
     */
    @Test
    void aReconstitutedRequestKeepsItsAssignmentsAndEveryField() {
        UUID id = UUID.randomUUID();
        Assignment stored = new Assignment(UUID.randomUUID(), FIRST_PROVIDER, AssignmentStatus.RIFIUTATO, null,
                T0.plusSeconds(60), T0.plusSeconds(120), "Sede al completo", T0.plusSeconds(120));
        ServiceRequest request = new ServiceRequest(id, REQUESTER, MEASURE, BeneficiaryType.NUCLEO, 3,
                "Preferibilmente al mattino", RequestStatus.IN_ATTESA, null, T0, T0, T0, T0.plusSeconds(120),
                List.of(stored), 7L);

        assertThat(request.getAssignments()).containsExactly(stored);
        assertThat(request.getId()).isEqualTo(id);
        assertThat(request.getRequesterId()).isEqualTo(REQUESTER);
        assertThat(request.getMeasureId()).isEqualTo(MEASURE);
        assertThat(request.getUpdatedAt()).isEqualTo(T0.plusSeconds(120));
        assertThat(request.getVersion()).isEqualTo(7L);
        assertThat(stored.getProviderId()).isEqualTo(FIRST_PROVIDER);
        assertThat(stored.getProposedAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(stored.getRespondedAt()).isEqualTo(T0.plusSeconds(120));
        assertThat(request.isAwaitingReassignment()).isTrue();
    }

    /**
     * Mutante: nel filtro di {@code isAwaitingReassignment} la condizione sullo stato sostituita con
     * "return true" (SURVIVED): basterebbe un incarico qualsiasi per chiedere la riassegnazione.
     * Con le sole operazioni del dominio una richiesta in attesa ha solo incarichi rifiutati, rinunciati
     * o scaduti, quindi il mutante sembra equivalente; non lo è per una richiesta ricostruita dal database
     * con un incarico ritirato (per esempio da dati importati): quella è "da assegnare", non "da riassegnare".
     */
    @Test
    void aWithdrawnAssignmentDoesNotMakeTheRequestWaitForReassignment() {
        Assignment withdrawn = new Assignment(UUID.randomUUID(), FIRST_PROVIDER, AssignmentStatus.RITIRATO, null,
                T0.plusSeconds(60), T0.plusSeconds(120));
        ServiceRequest request = new ServiceRequest(UUID.randomUUID(), REQUESTER, MEASURE, BeneficiaryType.PERSONA,
                null, null, RequestStatus.IN_ATTESA, null, T0, T0, T0, T0, List.of(withdrawn), 0L);

        assertThat(request.isAssignable()).isTrue();
        assertThat(request.isAwaitingReassignment()).isFalse();
    }

    // ---------------------------------------------------------------------------------------
    // Ricerca degli incarichi e valori restituiti
    // ---------------------------------------------------------------------------------------

    /**
     * Mutante: in {@code findAssignment} il confronto degli id sostituito con "return true" (SURVIVED):
     * verrebbe sempre restituito il primo incarico. Serve una richiesta con due incarichi in cui si agisce
     * sul secondo: con il mutante l'accettazione colpirebbe l'incarico già rifiutato e fallirebbe.
     */
    @Test
    void theSecondAssignmentIsFoundAndAcceptedNotTheFirst() {
        ServiceRequest request = newRequest();
        Assignment first = request.assignTo(FIRST_PROVIDER, T0.plusSeconds(60));
        request.declineAssignment(first.getId(), "Sede al completo", T0.plusSeconds(120));
        Assignment second = request.assignTo(SECOND_PROVIDER, T0.plusSeconds(180));

        assertThat(request.findAssignment(second.getId())).contains(second);

        request.acceptAssignment(second.getId(), appointment(), T0.plusSeconds(240));

        assertThat(second.getStatus()).isEqualTo(AssignmentStatus.ACCETTATO);
        assertThat(first.getStatus()).isEqualTo(AssignmentStatus.RIFIUTATO);
    }

    /**
     * Mutante: in {@code requireAssignment} l'eccezione "Incarico non trovato" sostituita con null
     * (NO_COVERAGE): nessun test usava l'id di un incarico che non appartiene alla richiesta.
     */
    @Test
    void anUnknownAssignmentIdIsRefused() {
        ServiceRequest request = newRequest();
        request.assignTo(FIRST_PROVIDER, T0.plusSeconds(60));

        assertThatThrownBy(() -> request.acceptAssignment(UUID.randomUUID(), appointment(), T0.plusSeconds(120)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Incarico non trovato");
        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
    }

    /**
     * Mutante: {@code acceptedAppointment} restituisce sempre {@code Optional.empty()} (SURVIVED):
     * i test controllavano solo il caso vuoto, dopo la rinuncia.
     */
    @Test
    void theAcceptedAppointmentIsExposed() {
        ServiceRequest request = newRequest();
        Assignment proposed = request.assignTo(FIRST_PROVIDER, T0.plusSeconds(60));
        request.acceptAssignment(proposed.getId(), appointment(), T0.plusSeconds(120));

        assertThat(request.acceptedAppointment()).contains(appointment());
    }

    /**
     * Mutanti su {@code Assignment.isCompleted}: "return true" (SURVIVED) e condizione negata (NO_COVERAGE).
     * Con "return true" {@code completedAssignment} restituirebbe anche un incarico solo accettato.
     * Il test prova tutti gli stati: solo EROGATA e NON_EROGATA chiudono l'incarico con un esito.
     */
    @Test
    void onlyTheTwoOutcomesCompleteAnAssignment() {
        for (AssignmentStatus status : AssignmentStatus.values()) {
            Assignment assignment = new Assignment(UUID.randomUUID(), FIRST_PROVIDER, status, null, T0, null);
            boolean outcome = status == AssignmentStatus.EROGATA || status == AssignmentStatus.NON_EROGATA;

            assertThat(assignment.isCompleted()).as(status.name()).isEqualTo(outcome);
        }

        ServiceRequest request = newRequest();
        Assignment accepted = request.assignTo(FIRST_PROVIDER, T0.plusSeconds(60));
        request.acceptAssignment(accepted.getId(), appointment(), T0.plusSeconds(120));
        assertThat(request.completedAssignment()).isEmpty();
    }

    /**
     * Mutanti: {@code getLabel} restituisce "" negli enum mostrati nelle pagine (NO_COVERAGE):
     * le etichette sono il testo che vedono OPT, Operatori e Banco.
     */
    @Test
    void everyStatusShownInThePagesHasALabel() {
        assertThat(RequestStatus.PROGRAMMATA.getLabel()).isEqualTo("Accettata");
        assertThat(AssignmentStatus.PROPOSTO.getLabel()).isEqualTo("In attesa di risposta");
        assertThat(BeneficiaryType.NUCLEO.getLabel()).isEqualTo("Nucleo familiare");
        assertThat(AppointmentModality.DISTANZA.getLabel()).isEqualTo("A distanza");
    }
}
