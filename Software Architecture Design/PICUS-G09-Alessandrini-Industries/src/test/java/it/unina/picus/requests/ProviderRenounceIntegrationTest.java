package it.unina.picus.requests;

import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.AvailabilitySlotDto;
import it.unina.picus.organizations.api.RecipientQueryService;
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
import java.util.List;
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
 * US#90 (ADR-032): l'erogatore rinuncia a un incarico già accettato prima dell'appuntamento.
 * Copre i criteri di accettazione AC1-AC5 e il ritorno della richiesta in attesa per la riassegnazione (US#93).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProviderRenounceIntegrationTest {

    private static final String BANCO_EMAIL = "banco.rinuncia@picus.it";
    private static final String REQUESTER_EMAIL = "richiedente.rinuncia@picus.it";
    private static final String PROVIDER_EMAIL = "erogatrice.rinuncia@picus.it";
    private static final String OTHER_PROVIDER_EMAIL = "altra.erogatrice.rinuncia@picus.it";
    private static final String PROVIDER_NAME = "OPT Erogatrice Caserta";
    private static final String REASON = "Imprevisto organizzativo della sede";

    @Autowired MockMvc mvc;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;
    @Autowired RecipientQueryService recipientQueryService;
    @Autowired CatalogService catalogService;
    @Autowired ServiceRequestRepository requestRepository;

    private UUID measureId;
    private UUID requesterId;
    private UUID providerId;
    private UUID otherProviderId;

    @BeforeEach
    void setUp() {
        measureId = catalogService.addMeasure("Sostegno psicologico", "Salute e Benessere", "Supporto");
        identityService.registerUser(BANCO_EMAIL, "password", Role.BANCO);
        requesterId = registerRecipient(REQUESTER_EMAIL, "OPT Richiedente Aversa", "Aversa (CE)", Set.of());
        providerId = registerRecipient(PROVIDER_EMAIL, PROVIDER_NAME, "Caserta (CE)", Set.of(measureId));
        otherProviderId = registerRecipient(OTHER_PROVIDER_EMAIL, "OPT Erogatrice Napoli", "Napoli (NA)", Set.of(measureId));
    }

    private UUID registerRecipient(String email, String name, String city, Set<UUID> offeredMeasures) {
        UUID id = identityService.registerUser(email, "password", Role.OPT);
        recipients.save(new Recipient(id, name, RecipientType.OPT, city, email, null, offeredMeasures, true));
        return id;
    }

    private static RequestPostProcessor as(String email, Role role) {
        return user(email).roles(role.name());
    }

    /** Richiesta proposta all'erogatrice, che crea uno slot fra una settimana e accetta l'incarico. */
    private Assignment acceptedAssignment() throws Exception {
        ServiceRequest request = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now());
        Assignment assignment = request.assignTo(providerId, Instant.now());
        requestRepository.save(request);

        mvc.perform(post("/calendario").with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("measureId", measureId.toString())
                        .param("date", LocalDate.now().plusDays(7).toString())
                        .param("startTime", "09:30")
                        .param("endTime", "10:30"))
                .andExpect(status().is3xxRedirection());
        UUID slotId = slotsOfProvider().getFirst().id();

        mvc.perform(post("/incarichi/{id}/accetta", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("slotId", slotId.toString())
                        .param("modality", "PRESENZA")
                        .param("location", "Via Garibaldi 5, Caserta")
                        .param("contactPerson", "Dott. Esposito"))
                .andExpect(status().is3xxRedirection());

        assertThat(slotsOfProvider().getFirst().booked()).isTrue();
        return assignment;
    }

    private List<AvailabilitySlotDto> slotsOfProvider() {
        return recipientQueryService.findAvailabilitiesByOperatorId(providerId);
    }

    private ServiceRequest requestOf(Assignment assignment) {
        return requestRepository.findByAssignmentIdAndProviderId(assignment.getId(), assignment.getProviderId()).orElseThrow();
    }

    @Test
    @DisplayName("AC1 + AC3: rinuncia valida, slot liberato, richiesta di nuovo in attesa e visibile a Banco e richiedente")
    void validRenounceReleasesSlotAndPutsRequestBackInAttesa() throws Exception {
        Assignment assignment = acceptedAssignment();

        mvc.perform(get("/incarichi").with(as(PROVIDER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Rinuncia all'incarico")));

        mvc.perform(post("/incarichi/{id}/rinuncia", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("reason", REASON))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/incarichi"))
                .andExpect(flash().attributeExists("successMessage"));

        ServiceRequest request = requestOf(assignment);
        Assignment renounced = request.findAssignment(assignment.getId()).orElseThrow();
        assertThat(renounced.getStatus()).isEqualTo(AssignmentStatus.RINUNCIATO);
        assertThat(renounced.getProviderReason()).isEqualTo(REASON);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(slotsOfProvider().getFirst().booked()).isFalse();
        assertThat(requestRepository.countUnseenByRequesterId(requesterId)).isEqualTo(1L);

        // Banco: vede la rinuncia con la motivazione nello storico
        mvc.perform(get("/banco/richieste/{id}", request.getId()).with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Rinunciato")))
                .andExpect(content().string(containsString(REASON)));

        // OPT richiedente: vede "In attesa" con avviso generico, senza nome né motivazione dell'erogatrice
        mvc.perform(get("/richieste").with(as(REQUESTER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("In attesa")))
                .andExpect(content().string(containsString("nuovo erogatore")))
                .andExpect(content().string(not(containsString(PROVIDER_NAME))))
                .andExpect(content().string(not(containsString(REASON))));
    }

    @Test
    @DisplayName("US#93: dopo la rinuncia il Banco riassegna la richiesta a un altro erogatore")
    void bancoReassignsTheRequestAfterRenounce() throws Exception {
        Assignment assignment = acceptedAssignment();
        mvc.perform(post("/incarichi/{id}/rinuncia", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("reason", REASON))
                .andExpect(status().is3xxRedirection());
        UUID requestId = requestOf(assignment).getId();

        mvc.perform(post("/banco/richieste/{id}/assegna", requestId).with(csrf()).with(as(BANCO_EMAIL, Role.BANCO))
                        .param("providerId", otherProviderId.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        ServiceRequest request = requestRepository.findById(requestId).orElseThrow();
        assertThat(request.getAssignments()).extracting(Assignment::getStatus)
                .containsExactlyInAnyOrder(AssignmentStatus.RINUNCIATO, AssignmentStatus.PROPOSTO);
        assertThat(request.getAssignments()).filteredOn(a -> a.getStatus() == AssignmentStatus.PROPOSTO)
                .extracting(Assignment::getProviderId).containsExactly(otherProviderId);
    }

    @Test
    @DisplayName("AC2: motivazione vuota o di soli spazi bloccata con messaggio, stato invariato")
    void blankReasonIsRejectedWithValidationMessage() throws Exception {
        Assignment assignment = acceptedAssignment();

        mvc.perform(post("/incarichi/{id}/rinuncia", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("reason", "    "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("La motivazione della rinuncia è obbligatoria")));

        ServiceRequest request = requestOf(assignment);
        assertThat(request.findAssignment(assignment.getId()).orElseThrow().getStatus()).isEqualTo(AssignmentStatus.ACCETTATO);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(slotsOfProvider().getFirst().booked()).isTrue();
    }

    @Test
    @DisplayName("AC4: incarico ancora proposto, azione non disponibile e invio diretto rifiutato")
    void proposedAssignmentCannotBeRenounced() throws Exception {
        ServiceRequest request = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now());
        Assignment proposed = request.assignTo(providerId, Instant.now());
        requestRepository.save(request);

        mvc.perform(get("/incarichi").with(as(PROVIDER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Rinuncia all'incarico"))));

        mvc.perform(post("/incarichi/{id}/rinuncia", proposed.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("reason", REASON))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(requestOf(proposed).findAssignment(proposed.getId()).orElseThrow().getStatus())
                .isEqualTo(AssignmentStatus.PROPOSTO);
    }

    @Test
    @DisplayName("AC4 + ADR-032: appuntamento già iniziato, rinuncia non più possibile")
    void renounceAfterAppointmentStartIsRejected() throws Exception {
        ServiceRequest request = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now());
        Assignment assignment = request.assignTo(providerId, Instant.now());
        request.acceptAssignment(assignment.getId(),
                AppointmentDetails.inPerson(LocalDate.now().minusDays(1), LocalTime.of(9, 0), LocalTime.of(10, 0),
                        "Via Garibaldi 5, Caserta", "Dott. Esposito"),
                Instant.now());
        requestRepository.save(request);

        mvc.perform(get("/incarichi").with(as(PROVIDER_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Rinuncia all'incarico"))));

        mvc.perform(post("/incarichi/{id}/rinuncia", assignment.getId()).with(csrf()).with(as(PROVIDER_EMAIL, Role.OPT))
                        .param("reason", REASON))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage", containsString("già iniziato")));

        assertThat(requestOf(assignment).getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
    }

    @Test
    @DisplayName("AC5: un altro erogatore riceve 404 identico a un incarico inesistente e lo stato non cambia")
    void otherProviderGets404AndNothingChanges() throws Exception {
        Assignment assignment = acceptedAssignment();

        MockHttpServletResponse crossUser = mvc.perform(post("/incarichi/{id}/rinuncia", assignment.getId())
                        .with(csrf()).with(as(OTHER_PROVIDER_EMAIL, Role.OPT))
                        .param("reason", REASON))
                .andExpect(status().isNotFound())
                .andReturn().getResponse();
        MockHttpServletResponse missing = mvc.perform(post("/incarichi/{id}/rinuncia", UUID.randomUUID())
                        .with(csrf()).with(as(OTHER_PROVIDER_EMAIL, Role.OPT))
                        .param("reason", REASON))
                .andExpect(status().isNotFound())
                .andReturn().getResponse();

        assertThat(crossUser.getContentAsString()).isEqualTo(missing.getContentAsString());
        ServiceRequest request = requestOf(assignment);
        assertThat(request.findAssignment(assignment.getId()).orElseThrow().getStatus()).isEqualTo(AssignmentStatus.ACCETTATO);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(slotsOfProvider().getFirst().booked()).isTrue();
    }

    @Test
    @DisplayName("AC5: anche un invio con motivazione vuota su un incarico altrui dà 404, non un errore di validazione")
    void otherProviderWithBlankReasonStillGets404() throws Exception {
        Assignment assignment = acceptedAssignment();

        mvc.perform(post("/incarichi/{id}/rinuncia", assignment.getId())
                        .with(csrf()).with(as(OTHER_PROVIDER_EMAIL, Role.OPT))
                        .param("reason", ""))
                .andExpect(status().isNotFound());
    }
}
