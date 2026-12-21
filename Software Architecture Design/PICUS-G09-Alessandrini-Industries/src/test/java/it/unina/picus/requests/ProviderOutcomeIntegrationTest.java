package it.unina.picus.requests;

import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.requests.domain.AppointmentDetails;
import it.unina.picus.requests.domain.Assignment;
import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.RequestStatus;
import it.unina.picus.requests.domain.ServiceRequest;
import it.unina.picus.requests.domain.ServiceRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US#92 (ADR-032): a fine erogazione l'erogatore registra l'esito dell'incarico accettato
 * ("Erogata" o "Non erogata" con motivazione) e la richiesta diventa "Completata".
 * La OPT richiedente e il Banco vedono l'esito aggiornato; prima della fine dell'appuntamento
 * il pulsante è disabilitato. Le date sono relative a oggi, così i test non scadono.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProviderOutcomeIntegrationTest {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final String BANCO_EMAIL = "banco.esito@picus.it";
    private static final String REQUESTER_EMAIL = "richiedente.esito@picus.it";
    private static final String PROVIDER_EMAIL = "erogatrice.esito@picus.it";
    private static final String OTHER_PROVIDER_EMAIL = "altra.erogatrice.esito@picus.it";
    private static final String PROVIDER_NAME = "OPT Erogatrice Esito Caserta";
    private static final String REASON = "Il beneficiario non si è presentato";
    private static final String MISSING_REASON = "La motivazione è obbligatoria se la misura non è stata erogata";

    @Autowired MockMvc mvc;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;
    @Autowired CatalogService catalogService;
    @Autowired ServiceRequestRepository requestRepository;

    private UUID measureId;
    private UUID legaleId;
    private UUID requesterId;
    private UUID providerId;

    @BeforeEach
    void setUp() {
        measureId = catalogService.addMeasure("Sostegno psicologico", "Salute e Benessere", "Supporto");
        legaleId = catalogService.addMeasure("Tutela legale", "Tutela Diritti e Finanza", "Consulenza legale");
        identityService.registerUser(BANCO_EMAIL, "password", Role.BANCO);
        requesterId = registerRecipient(REQUESTER_EMAIL, "OPT Richiedente Esito Aversa", "Aversa (CE)", Set.of());
        providerId = registerRecipient(PROVIDER_EMAIL, PROVIDER_NAME, "Caserta (CE)", Set.of(measureId));
        registerRecipient(OTHER_PROVIDER_EMAIL, "OPT Erogatrice Esito Napoli", "Napoli (NA)", Set.of(measureId));
    }

    private UUID registerRecipient(String email, String name, String city, Set<UUID> offeredMeasures) {
        UUID id = identityService.registerUser(email, "password", Role.OPT);
        recipients.save(new Recipient(id, name, RecipientType.OPT, city, email, null, offeredMeasures, true));
        return id;
    }

    private static RequestPostProcessor as(String email, Role role) {
        return user(email).roles(role.name());
    }

    /** Incarico accettato con appuntamento dalle 10:00 alle 11:00 del giorno indicato. */
    private Assignment acceptedAssignment(LocalDate appointmentDate) {
        Instant threeDaysAgo = Instant.now().minus(3, ChronoUnit.DAYS);
        ServiceRequest request = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, threeDaysAgo);
        Assignment assignment = request.assignTo(providerId, threeDaysAgo.plusSeconds(60));
        request.acceptAssignment(assignment.getId(),
                AppointmentDetails.inPerson(appointmentDate, LocalTime.of(10, 0), LocalTime.of(11, 0),
                        "Via Garibaldi 5, Caserta", "Dott. Esposito"),
                threeDaysAgo.plusSeconds(120));
        requestRepository.save(request);
        return assignment;
    }

    /** Appuntamento di ieri: è sicuramente finito. */
    private Assignment endedAssignment() {
        return acceptedAssignment(LocalDate.now(ROME).minusDays(1));
    }

    private ServiceRequest requestOf(Assignment assignment) {
        return requestRepository.findByAssignmentIdAndProviderId(assignment.getId(), providerId).orElseThrow();
    }

    private Assignment reloaded(Assignment assignment) {
        return requestOf(assignment).findAssignment(assignment.getId()).orElseThrow();
    }

    private void assertUnchanged(Assignment assignment) {
        assertThat(requestOf(assignment).getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(reloaded(assignment).getStatus()).isEqualTo(AssignmentStatus.ACCETTATO);
    }

    @Test
    @DisplayName("Esempio della issue: appuntamento finito, esito \"Erogata\", richiesta \"Completata\" visibile a OPT e Banco")
    void deliveredOutcomeCompletesTheRequestAndIsVisibleToRequesterAndBanco() throws Exception {
        Assignment assignment = endedAssignment();
        // la OPT richiedente apre le sue richieste: l'accettazione risulta già vista
        mvc.perform(get("/richieste").with(as(REQUESTER_EMAIL, Role.OPT))).andExpect(status().isOk());

        mvc.perform(get("/incarichi").with(as(PROVIDER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-target=\"outcome-" + assignment.getId() + "\"")))
                .andExpect(content().string(containsString("req-pill-assigned\">Accettato")))
                .andExpect(content().string(containsString("Registra esito")));

        mvc.perform(post("/incarichi/{id}/esito", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("outcome", "EROGATA"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/incarichi"))
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(requestOf(assignment).getStatus()).isEqualTo(RequestStatus.COMPLETATA);
        assertThat(reloaded(assignment).getStatus()).isEqualTo(AssignmentStatus.EROGATA);
        assertThat(reloaded(assignment).getClosedAt()).isNotNull();

        mvc.perform(get("/incarichi").with(as(PROVIDER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("req-pill-accepted\">Erogata")))
                .andExpect(content().string(containsString("Esito registrato:")))
                .andExpect(content().string(not(containsString("data-target=\"outcome-" + assignment.getId() + "\""))));

        // OPT richiedente: "Completata", esito e segnalazione di aggiornamento, senza l'erogatore
        mvc.perform(get("/richieste").with(as(REQUESTER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Completata")))
                .andExpect(content().string(containsString("Esito:")))
                .andExpect(content().string(containsString("Erogata")))
                .andExpect(content().string(containsString("Aggiornata")))
                .andExpect(content().string(not(containsString(PROVIDER_NAME))));

        // Banco: esito nell'elenco e nello storico degli incarichi
        mvc.perform(get("/banco/richieste").with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Completata")))
                .andExpect(content().string(containsString("Erogata")));
        mvc.perform(get("/banco/richieste/{id}", requestOf(assignment).getId()).with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Erogata")))
                .andExpect(content().string(containsString("Registrato il")));
    }

    @Test
    @DisplayName("\"Non erogata\" con motivazione e misura suggerita: la OPT vede motivo e misura con il link per richiederla")
    void notDeliveredWithReasonAndSuggestedMeasure() throws Exception {
        Assignment assignment = endedAssignment();

        mvc.perform(post("/incarichi/{id}/esito", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("outcome", "NON_EROGATA")
                        .param("reason", REASON)
                        .param("suggestedMeasureId", legaleId.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        Assignment closed = reloaded(assignment);
        assertThat(closed.getStatus()).isEqualTo(AssignmentStatus.NON_EROGATA);
        assertThat(closed.getProviderReason()).isEqualTo(REASON);
        assertThat(closed.getSuggestedMeasureId()).isEqualTo(legaleId);
        assertThat(requestOf(assignment).getStatus()).isEqualTo(RequestStatus.COMPLETATA);

        mvc.perform(get("/richieste").with(as(REQUESTER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Non erogata")))
                .andExpect(content().string(containsString(REASON)))
                .andExpect(content().string(containsString("Tutela legale")))
                .andExpect(content().string(containsString("/richieste/nuova?measureId=" + legaleId)))
                .andExpect(content().string(not(containsString(PROVIDER_NAME))));

        mvc.perform(get("/banco/richieste/{id}", requestOf(assignment).getId()).with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Non erogata")))
                .andExpect(content().string(containsString(REASON)))
                .andExpect(content().string(containsString("Misura suggerita")))
                .andExpect(content().string(containsString("Tutela legale")));

        mvc.perform(get("/incarichi").with(as(PROVIDER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("req-pill-rejected\">Non erogata")))
                .andExpect(content().string(containsString(REASON)))
                .andExpect(content().string(containsString("Tutela legale")));
    }

    @Test
    @DisplayName("\"Non erogata\" senza motivazione: messaggio nel form e nessun cambio di stato")
    void notDeliveredWithoutReasonIsRejected() throws Exception {
        Assignment assignment = endedAssignment();

        mvc.perform(post("/incarichi/{id}/esito", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("outcome", "NON_EROGATA")
                        .param("reason", "   "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(MISSING_REASON)));

        assertUnchanged(assignment);
    }

    @Test
    @DisplayName("Esito non indicato: messaggio nel form e nessun cambio di stato")
    void missingOutcomeIsRejected() throws Exception {
        Assignment assignment = endedAssignment();

        mvc.perform(post("/incarichi/{id}/esito", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Indica se la misura è stata erogata oppure no")));

        assertUnchanged(assignment);
    }

    @Test
    @DisplayName("Prima della fine dell'appuntamento il pulsante è disabilitato e un invio diretto è respinto")
    void beforeTheEndTheButtonIsDisabledAndTheOutcomeIsRejected() throws Exception {
        Assignment assignment = acceptedAssignment(LocalDate.now(ROME).plusDays(1));

        mvc.perform(get("/incarichi").with(as(PROVIDER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Disponibile dopo la fine dell")))
                .andExpect(content().string(not(containsString("data-target=\"outcome-" + assignment.getId() + "\""))));

        mvc.perform(post("/incarichi/{id}/esito", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("outcome", "EROGATA"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage", containsString("dopo la fine")));

        assertUnchanged(assignment);
    }

    @Test
    @DisplayName("Un incarico solo proposto non ha esito")
    void aProposedAssignmentCannotBeClosed() throws Exception {
        ServiceRequest request = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now());
        Assignment assignment = request.assignTo(providerId, Instant.now());
        requestRepository.save(request);

        mvc.perform(post("/incarichi/{id}/esito", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("outcome", "EROGATA"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(requestOf(assignment).getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(reloaded(assignment).getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);
    }

    @Test
    @DisplayName("Una misura suggerita non attiva nel catalogo è respinta")
    void aDeactivatedSuggestedMeasureIsRejected() throws Exception {
        Assignment assignment = endedAssignment();
        catalogService.deactivateMeasure(legaleId);

        mvc.perform(post("/incarichi/{id}/esito", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("outcome", "EROGATA")
                        .param("suggestedMeasureId", legaleId.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage", containsString("non è attiva")));

        assertUnchanged(assignment);
    }

    @Test
    @DisplayName("ADR-012: un altro erogatore riceve 404 identico a un incarico inesistente, anche con form non valido")
    void otherProviderGets404AndNothingChanges() throws Exception {
        Assignment assignment = endedAssignment();

        MockHttpServletResponse crossUser = mvc.perform(post("/incarichi/{id}/esito", assignment.getId())
                        .with(csrf()).with(as(OTHER_PROVIDER_EMAIL, Role.OPT))
                        .param("outcome", "EROGATA"))
                .andExpect(status().isNotFound())
                .andReturn().getResponse();
        MockHttpServletResponse unknown = mvc.perform(post("/incarichi/{id}/esito", UUID.randomUUID())
                        .with(csrf()).with(as(OTHER_PROVIDER_EMAIL, Role.OPT))
                        .param("outcome", "EROGATA"))
                .andExpect(status().isNotFound())
                .andReturn().getResponse();
        assertThat(crossUser.getContentAsString()).isEqualTo(unknown.getContentAsString());

        mvc.perform(post("/incarichi/{id}/esito", assignment.getId()).with(csrf()).with(as(OTHER_PROVIDER_EMAIL, Role.OPT))
                        .param("outcome", "NON_EROGATA"))
                .andExpect(status().isNotFound());

        assertUnchanged(assignment);
    }

    @Test
    @DisplayName("Il link della misura suggerita apre la nuova richiesta con la misura già selezionata")
    void newRequestFormPreselectsTheSuggestedMeasure() throws Exception {
        String html = mvc.perform(get("/richieste/nuova").param("measureId", legaleId.toString())
                        .with(as(REQUESTER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        int value = html.indexOf("value=\"" + legaleId + "\"");
        assertThat(value).isPositive();
        String option = html.substring(html.lastIndexOf("<option", value), html.indexOf(">", value) + 1);
        assertThat(option).contains("selected");
    }
}
