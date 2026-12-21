package it.unina.picus.requests;

import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.AvailabilitySlotDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US#93 (ADR-032): riassegnazione dopo il rifiuto o la rinuncia dell'erogatore.
 * Se annulla il Banco o l'OPT richiedente, l'incarico attivo viene ritirato e la richiesta
 * resta annullata, senza possibilità di riassegnarla.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BancoReassignmentIntegrationTest {

    private static final String BANCO_EMAIL = "banco.riassegna@picus.it";
    private static final String REQUESTER_EMAIL = "richiedente.riassegna@picus.it";
    private static final String FIRST_PROVIDER_EMAIL = "primo.erogatore.riassegna@picus.it";
    private static final String SECOND_PROVIDER_EMAIL = "secondo.erogatore.riassegna@picus.it";
    private static final String REASON = "Imprevisto organizzativo della sede";
    private static final String REASSIGN_NOTE = "scegli un nuovo erogatore";

    @Autowired MockMvc mvc;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;
    @Autowired RecipientQueryService recipientQueryService;
    @Autowired CatalogService catalogService;
    @Autowired ServiceRequestRepository requestRepository;

    private UUID measureId;
    private UUID requesterId;
    private UUID firstProviderId;
    private UUID secondProviderId;

    @BeforeEach
    void setUp() {
        measureId = catalogService.addMeasure("Sostegno psicologico", "Salute e Benessere", "Supporto");
        identityService.registerUser(BANCO_EMAIL, "password", Role.BANCO);
        requesterId = registerRecipient(REQUESTER_EMAIL, "OPT Richiedente Aversa", "Aversa (CE)", Set.of());
        firstProviderId = registerRecipient(FIRST_PROVIDER_EMAIL, "OPT Primo Erogatore", "Caserta (CE)", Set.of(measureId));
        secondProviderId = registerRecipient(SECOND_PROVIDER_EMAIL, "OPT Secondo Erogatore", "Napoli (NA)", Set.of(measureId));
    }

    private UUID registerRecipient(String email, String name, String city, Set<UUID> offeredMeasures) {
        UUID id = identityService.registerUser(email, "password", Role.OPT);
        recipients.save(new Recipient(id, name, RecipientType.OPT, city, email, null, offeredMeasures, true));
        return id;
    }

    private static RequestPostProcessor as(String email, Role role) {
        return user(email).roles(role.name());
    }

    private UUID submittedRequest() {
        ServiceRequest request = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now());
        requestRepository.save(request);
        return request.getId();
    }

    /** Il Banco propone la richiesta all'erogatore indicato, dalla pagina di dettaglio. */
    private void bancoAssigns(UUID requestId, UUID providerId) throws Exception {
        mvc.perform(post("/banco/richieste/{id}/assegna", requestId).with(csrf()).with(as(BANCO_EMAIL, Role.BANCO))
                        .param("providerId", providerId.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));
    }

    private Assignment activeAssignment(UUID requestId) {
        return reload(requestId).getAssignments().stream().filter(Assignment::isActive).findFirst().orElseThrow();
    }

    private ServiceRequest reload(UUID requestId) {
        return requestRepository.findById(requestId).orElseThrow();
    }

    /** Il primo erogatore crea uno slot fra una settimana e accetta l'incarico proposto. */
    private Assignment firstProviderAccepts(UUID requestId) throws Exception {
        mvc.perform(post("/calendario").with(csrf()).with(as(FIRST_PROVIDER_EMAIL, Role.OPT))
                        .param("measureId", measureId.toString())
                        .param("date", LocalDate.now().plusDays(7).toString())
                        .param("startTime", "09:30")
                        .param("endTime", "10:30"))
                .andExpect(status().is3xxRedirection());
        UUID slotId = slotsOfFirstProvider().getFirst().id();
        Assignment assignment = activeAssignment(requestId);

        mvc.perform(post("/incarichi/{id}/accetta", assignment.getId()).with(csrf()).with(as(FIRST_PROVIDER_EMAIL, Role.OPT))
                        .param("slotId", slotId.toString())
                        .param("modality", "PRESENZA")
                        .param("location", "Via Garibaldi 5, Caserta")
                        .param("contactPerson", "Dott. Esposito"))
                .andExpect(status().is3xxRedirection());
        assertThat(reload(requestId).getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        return assignment;
    }

    private List<AvailabilitySlotDto> slotsOfFirstProvider() {
        return recipientQueryService.findAvailabilitiesByOperatorId(firstProviderId);
    }

    /** Voce dell'elenco di assegnazione (select "providerId") relativa all'erogatore indicato. */
    private static String optionOf(String html, String providerName) {
        int start = html.indexOf("<option", html.indexOf("id=\"providerId\""));
        while (start >= 0) {
            int end = html.indexOf("</option>", start);
            String option = html.substring(start, end);
            if (option.contains(providerName)) {
                return option;
            }
            start = html.indexOf("<option", end);
        }
        throw new AssertionError("Nessuna voce per " + providerName);
    }

    /** Il Banco prova a riassegnare una richiesta annullata: riceve un errore e non nasce alcun incarico. */
    private void reassignmentIsRefused(UUID requestId) throws Exception {
        mvc.perform(get("/banco/richieste/{id}", requestId).with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Annullata")))
                .andExpect(content().string(containsString("Ritirato")))
                .andExpect(content().string(not(containsString("id=\"assign-form\""))));

        mvc.perform(post("/banco/richieste/{id}/assegna", requestId).with(csrf()).with(as(BANCO_EMAIL, Role.BANCO))
                        .param("providerId", secondProviderId.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("errorMessage"));

        ServiceRequest request = reload(requestId);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(request.getAssignments()).extracting(Assignment::getStatus).containsExactly(AssignmentStatus.RITIRATO);
        assertThat(request.isAwaitingReassignment()).isFalse();

        mvc.perform(get("/banco/richieste").with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Da riassegnare"))));
    }

    @Test
    @DisplayName("AC1 + AC3: dopo il rifiuto la richiesta è \"Da riassegnare\", lo storico mostra il rifiuto e il Banco la inoltra a un nuovo erogatore")
    void afterDeclineTheBancoSeesTheOutcomeAndForwardsToANewProvider() throws Exception {
        UUID requestId = submittedRequest();
        bancoAssigns(requestId, firstProviderId);
        Assignment first = activeAssignment(requestId);

        mvc.perform(post("/incarichi/{id}/rifiuta", first.getId()).with(csrf()).with(as(FIRST_PROVIDER_EMAIL, Role.OPT))
                        .param("reason", "Sede momentaneamente satura"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        // Elenco: la richiesta è di nuovo tra quelle da assegnare, in stato "In attesa"
        mvc.perform(get("/banco/richieste").with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("In attesa")))
                .andExpect(content().string(containsString("Da riassegnare")));

        // Dettaglio: storico con il rifiuto e la motivazione dell'erogatore, avviso e primo erogatore segnalato nell'elenco di assegnazione
        String detail = mvc.perform(get("/banco/richieste/{id}", requestId).with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Rifiutato")))
                .andExpect(content().string(containsString("Sede momentaneamente satura")))
                .andExpect(content().string(containsString(REASSIGN_NOTE)))
                .andExpect(content().string(containsString("id=\"assign-form\"")))
                .andReturn().getResponse().getContentAsString();
        // solo il primo erogatore è segnalato, il secondo no
        assertThat(optionOf(detail, "OPT Primo Erogatore")).contains("ha rifiutato in precedenza");
        assertThat(optionOf(detail, "OPT Secondo Erogatore")).doesNotContain("in precedenza");

        bancoAssigns(requestId, secondProviderId);

        ServiceRequest request = reload(requestId);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(request.getAssignments()).extracting(Assignment::getStatus)
                .containsExactlyInAnyOrder(AssignmentStatus.RIFIUTATO, AssignmentStatus.PROPOSTO);
        assertThat(activeAssignment(requestId).getProviderId()).isEqualTo(secondProviderId);
        assertThat(request.isAwaitingReassignment()).isFalse();

        // Dopo la nuova proposta la richiesta non è più "Da riassegnare"
        mvc.perform(get("/banco/richieste").with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("In attesa di risposta")))
                .andExpect(content().string(not(containsString("Da riassegnare"))));
    }

    @Test
    @DisplayName("AC1 + AC3: dopo la rinuncia dell'erogatore la richiesta è \"Da riassegnare\" e lo storico mostra la rinuncia")
    void afterRenounceTheRequestIsToReassign() throws Exception {
        UUID requestId = submittedRequest();
        bancoAssigns(requestId, firstProviderId);
        Assignment first = firstProviderAccepts(requestId);

        mvc.perform(post("/incarichi/{id}/rinuncia", first.getId()).with(csrf()).with(as(FIRST_PROVIDER_EMAIL, Role.OPT))
                        .param("reason", REASON))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        mvc.perform(get("/banco/richieste").with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Da riassegnare")));

        mvc.perform(get("/banco/richieste/{id}", requestId).with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Rinunciato")))
                .andExpect(content().string(containsString(REASON)))
                .andExpect(content().string(containsString(REASSIGN_NOTE)))
                .andExpect(content().string(containsString("ha rinunciato in precedenza")));

        bancoAssigns(requestId, secondProviderId);
        assertThat(activeAssignment(requestId).getProviderId()).isEqualTo(secondProviderId);
    }

    @Test
    @DisplayName("AC2: annullamento del Banco con incarico proposto, incarico ritirato e richiesta non riassegnabile")
    void bancoCancellationWithdrawsTheProposedAssignmentAndBlocksReassignment() throws Exception {
        UUID requestId = submittedRequest();
        bancoAssigns(requestId, firstProviderId);

        mvc.perform(post("/banco/richieste/{id}/annulla", requestId).with(csrf()).with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        reassignmentIsRefused(requestId);
    }

    @Test
    @DisplayName("AC2: annullamento dell'OPT richiedente con incarico accettato, incarico ritirato, slot liberato e richiesta non riassegnabile")
    void requesterCancellationWithdrawsTheAcceptedAssignmentAndBlocksReassignment() throws Exception {
        UUID requestId = submittedRequest();
        bancoAssigns(requestId, firstProviderId);
        firstProviderAccepts(requestId);
        assertThat(slotsOfFirstProvider().getFirst().booked()).isTrue();

        mvc.perform(post("/richieste/{id}/annulla", requestId).with(csrf()).with(as(REQUESTER_EMAIL, Role.OPT)))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(slotsOfFirstProvider().getFirst().booked()).isFalse();
        reassignmentIsRefused(requestId);
    }
}
