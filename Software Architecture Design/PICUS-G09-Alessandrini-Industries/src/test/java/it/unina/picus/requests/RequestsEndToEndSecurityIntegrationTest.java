package it.unina.picus.requests;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.AvailabilitySlotDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.requests.application.RequestService;
import it.unina.picus.requests.domain.Assignment;
import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.RequestStatus;
import it.unina.picus.requests.domain.ServiceRequest;
import it.unina.picus.requests.domain.ServiceRequestRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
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
 * Test di integrazione end-to-end e sicurezza per le US lato OPT (#11, #21, #27, #68)
 * secondo ADR-016, ADR-017, ADR-018, ADR-021 e QS#28.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RequestsEndToEndSecurityIntegrationTest {

    private static final String OPT_REQ_EMAIL = "req.opt@picus.it";
    private static final String OPT_PROV_B_EMAIL = "provb.opt@picus.it";
    private static final String OPT_PROV_C_EMAIL = "provc.opt@picus.it";
    private static final String OPERATORE_EMAIL = "op.req@picus.it";
    private static final String BANCO_EMAIL = "banco.req@picus.it";

    @Autowired MockMvc mvc;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;
    @Autowired RecipientQueryService recipientQueryService;
    @Autowired CatalogService catalogService;
    @Autowired ServiceRequestRepository requestRepository;
    @Autowired RequestService requestService;
    @Autowired EntityManager entityManager;

    private UUID requesterId;
    private UUID providerBId;
    private UUID providerCId;
    private UUID measureId;

    private ListAppender<ILoggingEvent> logs;
    private Logger serviceLogger;

    @BeforeEach
    void setupUsersAndCatalog() {
        measureId = catalogService.addMeasure("Sostegno psicologico", "Salute e Benessere", "Supporto");

        identityService.registerUser(BANCO_EMAIL, "password", Role.BANCO);
        requesterId = registerRecipient(OPT_REQ_EMAIL, "OPT Richiedente Aversa", Role.OPT, RecipientType.OPT, "Aversa (CE)", Set.of());
        providerBId = registerRecipient(OPT_PROV_B_EMAIL, "OPT Erogatrice Caserta", Role.OPT, RecipientType.OPT, "Caserta (CE)", Set.of(measureId));
        providerCId = registerRecipient(OPT_PROV_C_EMAIL, "OPT Erogatrice Napoli", Role.OPT, RecipientType.OPT, "Napoli (NA)", Set.of(measureId));
        registerRecipient(OPERATORE_EMAIL, "Dr. Operatore Test", Role.OPERATORE, RecipientType.OPERATORE, "Napoli (NA)", Set.of(measureId));

        serviceLogger = (Logger) LoggerFactory.getLogger(RequestService.class);
        logs = new ListAppender<>();
        logs.start();
        serviceLogger.addAppender(logs);
        serviceLogger.setLevel(Level.INFO);
    }

    @AfterEach
    void detachLogs() {
        serviceLogger.detachAppender(logs);
        serviceLogger.setLevel(null);
    }

    private UUID registerRecipient(String email, String name, Role role, RecipientType type, String city, Set<UUID> offeredMeasures) {
        UUID id = identityService.registerUser(email, "password", role);
        recipients.save(new Recipient(id, name, type, city, email, null, offeredMeasures, true));
        return id;
    }

    private static RequestPostProcessor asUser(String email, Role role) {
        return user(email).roles(role.name());
    }

    @Test
    @DisplayName("E2E OPT: invio (US#11), monitoraggio (US#27), rifiuto (US#68) e accettazione (US#21)")
    void fullOptLifecycleAcrossSubmitDeclineAndAccept() throws Exception {
        // 1. US#11: OPT richiedente invia la richiesta tramite web form
        mvc.perform(post("/richieste/nuova").with(csrf()).with(asUser(OPT_REQ_EMAIL, Role.OPT))
                        .param("measureId", measureId.toString())
                        .param("beneficiaryType", "NUCLEO")
                        .param("householdSize", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/richieste"));

        List<ServiceRequest> saved = requestRepository.findByRequesterIdOrderByCreatedAtDesc(requesterId);
        assertThat(saved).hasSize(1);
        ServiceRequest req = saved.getFirst();
        assertThat(req.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(requestRepository.countUnseenByRequesterId(requesterId)).isEqualTo(0L);

        // 2. Il Banco assegna a OPT Erogatrice B (simulato sul dominio in attesa di US#38)
        Assignment assignmentB = req.assignTo(providerBId, Instant.now().plusSeconds(10));
        requestRepository.save(req);

        // L'erogatrice B vede l'incarico con il comune della richiedente (ma non il nome)
        mvc.perform(get("/incarichi").with(asUser(OPT_PROV_B_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Aversa (CE)")))
                .andExpect(content().string(not(containsString("OPT Richiedente Aversa"))));

        // 3. US#68: Erogatrice B rifiuta l'incarico con motivazione
        mvc.perform(post("/incarichi/{id}/rifiuta", assignmentB.getId()).with(csrf())
                        .with(asUser(OPT_PROV_B_EMAIL, Role.OPT))
                        .param("reason", "Sede momentaneamente satura"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/incarichi"));

        // US#27: l'OPT richiedente vede sempre "In attesa" e nessun dettaglio sugli erogatori interpellati
        mvc.perform(get("/richieste").with(asUser(OPT_REQ_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("In attesa")))
                .andExpect(content().string(not(containsString("OPT Erogatrice Caserta"))));

        ServiceRequest afterDecline = requestRepository.findById(req.getId()).orElseThrow();
        assertThat(afterDecline.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(requestRepository.countUnseenByRequesterId(requesterId)).isEqualTo(0L);

        // 4. Il Banco riassegna la richiesta a OPT Erogatrice C
        Assignment assignmentC = afterDecline.assignTo(providerCId, Instant.now().plusSeconds(20));
        requestRepository.save(afterDecline);

        // Erogatrice C registra uno slot reale tramite le API /calendario del modulo organizations
        LocalDate slotDate = LocalDate.now().plusDays(7);
        mvc.perform(post("/calendario").with(csrf()).with(asUser(OPT_PROV_C_EMAIL, Role.OPT))
                        .param("measureId", measureId.toString())
                        .param("date", slotDate.toString())
                        .param("startTime", "09:30")
                        .param("endTime", "10:30"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/calendario"));

        List<AvailabilitySlotDto> cSlots = recipientQueryService.findAvailabilitiesByOperatorId(providerCId);
        assertThat(cSlots).hasSize(1);
        UUID slotId = cSlots.getFirst().id();
        assertThat(cSlots.getFirst().booked()).isFalse();

        // 5. US#21: Erogatrice C accetta selezionando lo slot e fissa i dettagli dell'appuntamento
        mvc.perform(post("/incarichi/{id}/accetta", assignmentC.getId()).with(csrf())
                        .with(asUser(OPT_PROV_C_EMAIL, Role.OPT))
                        .param("slotId", slotId.toString())
                        .param("modality", "PRESENZA")
                        .param("location", "Via Garibaldi 5, Napoli")
                        .param("contactPerson", "Dott. Esposito"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/incarichi"));

        assertThat(recipientQueryService.findAvailabilitiesByOperatorId(providerCId).getFirst().booked()).isTrue();

        // Badge OPT richiedente incrementato a 1 prima della visita (ADR-018)
        assertThat(requestRepository.countUnseenByRequesterId(requesterId)).isEqualTo(1L);

        // 6. US#27: OPT richiedente apre /richieste -> vede "Programmata" + appuntamento, senza nome erogatore, e badge a 0
        mvc.perform(get("/richieste").with(asUser(OPT_REQ_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Programmata")))
                .andExpect(content().string(containsString("Via Garibaldi 5, Napoli")))
                .andExpect(content().string(containsString("Dott. Esposito")))
                .andExpect(content().string(not(containsString("OPT Erogatrice Napoli"))));

        assertThat(requestRepository.countUnseenByRequesterId(requesterId)).isEqualTo(0L);
    }

    @Test
    @DisplayName("QS#28 & ADR-021: tentativo IDOR su incarico altrui dà 404 identico a inesistente e log WARN")
    void idorAttemptOnOtherProvidersAssignmentReturns404AndLogsWarn() throws Exception {
        ServiceRequest req = ServiceRequest.submit(
                requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now());
        Assignment ofB = req.assignTo(providerBId, Instant.now().plusSeconds(5));
        requestRepository.save(req);

        MockHttpServletResponse crossUser = mvc.perform(post("/incarichi/{id}/rifiuta", ofB.getId())
                        .with(csrf()).with(asUser(OPT_REQ_EMAIL, Role.OPT)))
                .andExpect(status().isNotFound())
                .andReturn().getResponse();

        MockHttpServletResponse missing = mvc.perform(post("/incarichi/{id}/rifiuta", UUID.randomUUID())
                        .with(csrf()).with(asUser(OPT_REQ_EMAIL, Role.OPT)))
                .andExpect(status().isNotFound())
                .andReturn().getResponse();

        assertThat(crossUser.getStatus()).isEqualTo(missing.getStatus());
        assertThat(crossUser.getContentAsString()).isEqualTo(missing.getContentAsString());

        ServiceRequest unchanged = requestRepository.findById(req.getId()).orElseThrow();
        assertThat(unchanged.findAssignment(ofB.getId()).orElseThrow().getStatus())
                .isEqualTo(AssignmentStatus.PROPOSTO);

        assertThat(logs.list)
                .anyMatch(e -> e.getLevel() == Level.WARN
                        && e.getFormattedMessage().contains("Accesso negato")
                        && e.getFormattedMessage().contains(requesterId.toString())
                        && e.getFormattedMessage().contains(ofB.getId().toString()))
                .anyMatch(e -> e.getLevel() == Level.INFO
                        && e.getFormattedMessage().contains("Risorsa inesistente"));
    }

    @Test
    @DisplayName("US#35: il Banco vede la richiesta inviata, con nome della OPT e storico degli incarichi")
    void bancoSeesReceivedRequestAndAssignmentHistory() throws Exception {
        ServiceRequest req = ServiceRequest.submit(requesterId, measureId,
                BeneficiaryType.PERSONA, null, Instant.now());
        req.assignTo(providerBId, Instant.now().plusSeconds(10));
        requestRepository.save(req);

        mvc.perform(get("/banco/richieste").with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT Richiedente Aversa")))
                .andExpect(content().string(containsString("Sostegno psicologico")))
                .andExpect(content().string(containsString("Assegnata")));

        mvc.perform(get("/banco/richieste/" + req.getId()).with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT Erogatrice Caserta")))
                .andExpect(content().string(containsString("In attesa di risposta")));

        mvc.perform(get("/banco/richieste/" + UUID.randomUUID()).with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("ADR-018: il badge del Banco conta le richieste in attesa senza incarico attivo")
    void bancoBadgeCountsRequestsToHandle() throws Exception {
        requestRepository.save(ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now()));
        ServiceRequest proposed = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now());
        proposed.assignTo(providerBId, Instant.now().plusSeconds(10));
        requestRepository.save(proposed);

        mvc.perform(get("/banco/richieste").with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("dash-notif-count")))
                .andExpect(content().string(matchesPattern(
                        "(?s).*<span class=\"dash-notif-count\">1</span>.*")));
    }

    @Test
    @DisplayName("US#38: il Banco assegna la richiesta a un erogatore idoneo, che la vede nella propria coda")
    void bancoAssignsRequestAndProviderSeesItInQueue() throws Exception {
        ServiceRequest req = ServiceRequest.submit(requesterId, measureId,
                BeneficiaryType.PERSONA, null, Instant.now());
        requestRepository.save(req);

        mvc.perform(get("/banco/richieste/" + req.getId()).with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"" + providerCId + "\"")))
                .andExpect(content().string(containsString("Dr. Operatore Test")))
                .andExpect(content().string(not(containsString("value=\"" + requesterId + "\""))));

        mvc.perform(post("/banco/richieste/{id}/assegna", req.getId())
                        .param("providerId", providerCId.toString())
                        .with(csrf()).with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(redirectedUrl("/banco/richieste/" + req.getId()))
                .andExpect(flash().attribute("successMessage", "Richiesta proposta all'erogatore selezionato"));

        entityManager.flush();
        entityManager.clear();
        ServiceRequest saved = requestRepository.findById(req.getId()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(saved.getAssignments()).singleElement().satisfies(a -> {
            assertThat(a.getProviderId()).isEqualTo(providerCId);
            assertThat(a.getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);
        });

        mvc.perform(get("/banco/richieste/" + req.getId()).with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(content().string(containsString("Assegnata")))
                .andExpect(content().string(not(containsString("assign-form"))));

        mvc.perform(get("/incarichi").with(asUser(OPT_PROV_C_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sostegno psicologico")))
                .andExpect(content().string(containsString("Aversa (CE)")));

        // A second proposal while the first is pending is refused, and the request is unchanged.
        mvc.perform(post("/banco/richieste/{id}/assegna", req.getId())
                        .param("providerId", providerBId.toString())
                        .with(csrf()).with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(flash().attribute("errorMessage", "La richiesta ha già un incarico attivo"));
        entityManager.clear();
        assertThat(requestRepository.findById(req.getId()).orElseThrow().getAssignments()).hasSize(1);
    }

    @Test
    @DisplayName("US#38: OPT e Operatore non possono assegnare (403), richiesta inesistente 404")
    void assignIsForbiddenToNonBancoAndUnknownRequestIs404() throws Exception {
        ServiceRequest req = ServiceRequest.submit(requesterId, measureId,
                BeneficiaryType.PERSONA, null, Instant.now());
        requestRepository.save(req);

        mvc.perform(post("/banco/richieste/{id}/assegna", req.getId()).param("providerId", providerBId.toString())
                        .with(csrf()).with(asUser(OPT_REQ_EMAIL, Role.OPT)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/banco/richieste/{id}/assegna", req.getId()).param("providerId", providerBId.toString())
                        .with(csrf()).with(asUser(OPERATORE_EMAIL, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/banco/richieste/{id}/assegna", UUID.randomUUID()).param("providerId", providerBId.toString())
                        .with(csrf()).with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isNotFound());

        assertThat(requestRepository.findById(req.getId()).orElseThrow().getAssignments()).isEmpty();
    }

    @Test
    @DisplayName("ADR-021 RBAC: OPT e Operatore 403 su /banco/richieste/**")
    void bancoRequestRoutesAreForbiddenToOptAndOperatore() throws Exception {
        mvc.perform(get("/banco/richieste").with(asUser(OPT_REQ_EMAIL, Role.OPT)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/richieste/" + UUID.randomUUID()).with(asUser(OPT_REQ_EMAIL, Role.OPT)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/richieste").with(asUser(OPERATORE_EMAIL, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/banco/richieste/" + UUID.randomUUID() + "/annulla").with(csrf()).with(asUser(OPT_REQ_EMAIL, Role.OPT)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/banco/richieste/" + UUID.randomUUID() + "/annulla").with(csrf()).with(asUser(OPERATORE_EMAIL, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/banco/richieste/" + UUID.randomUUID() + "/rifiuta").with(csrf()).with(asUser(OPT_REQ_EMAIL, Role.OPT))
                        .param("reason", "Motivo"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/banco/richieste/" + UUID.randomUUID() + "/rifiuta").with(csrf()).with(asUser(OPERATORE_EMAIL, Role.OPERATORE))
                        .param("reason", "Motivo"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("ADR-021 RBAC: Operatore 403 su /richieste/**, Banco 403 su /richieste/** e /incarichi/**")
    void rbacEnforcesRouteSeparation() throws Exception {
        mvc.perform(get("/richieste").with(asUser(OPERATORE_EMAIL, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/richieste/nuova").with(asUser(OPERATORE_EMAIL, Role.OPERATORE)))
                .andExpect(status().isNotFound());

        mvc.perform(get("/richieste").with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/richieste/{id}/annulla", UUID.randomUUID()).with(csrf()).with(asUser(OPERATORE_EMAIL, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/richieste/{id}/annulla", UUID.randomUUID()).with(csrf()).with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/incarichi").with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isNotFound());
    }

   @Test
    @DisplayName("US#29 & ADR-020: annullamento HTTP lato Banco da PROGRAMMATA libera lo slot prenotato e ritira l'incarico")
    void bancoCancelsProgrammataRequestAndFreesBookedSlot() throws Exception {
        ServiceRequest req = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now());
        Assignment assignmentC = req.assignTo(providerCId, Instant.now().plusSeconds(5));
        requestRepository.save(req);

        LocalDate slotDate = LocalDate.now().plusDays(8);
        mvc.perform(post("/calendario").with(csrf()).with(asUser(OPT_PROV_C_EMAIL, Role.OPT))
                        .param("measureId", measureId.toString())
                        .param("date", slotDate.toString())
                        .param("startTime", "14:00")
                        .param("endTime", "15:00"))
                .andExpect(status().is3xxRedirection());

        UUID slotId = recipientQueryService.findAvailabilitiesByOperatorId(providerCId).getFirst().id();
        mvc.perform(post("/incarichi/{id}/accetta", assignmentC.getId()).with(csrf())
                        .with(asUser(OPT_PROV_C_EMAIL, Role.OPT))
                        .param("slotId", slotId.toString())
                        .param("modality", "DISTANZA")
                        .param("videoCallLink", "https://meet.test/banco-us29"))
                .andExpect(status().is3xxRedirection());

        assertThat(recipientQueryService.findAvailabilitiesByOperatorId(providerCId).getFirst().booked()).isTrue();

        mvc.perform(post("/banco/richieste/{id}/annulla", req.getId()).with(csrf())
                        .with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/richieste/" + req.getId()))
                .andExpect(flash().attribute("successMessage", "Richiesta annullata"));

        ServiceRequest cancelled = requestRepository.findById(req.getId()).orElseThrow();
        assertThat(cancelled.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(cancelled.findAssignment(assignmentC.getId()).orElseThrow().getStatus())
                .isEqualTo(AssignmentStatus.RITIRATO);
        assertThat(recipientQueryService.findAvailabilitiesByOperatorId(providerCId).getFirst().booked()).isFalse();

        // Un secondo tentativo sullo stato terminale ANNULLATA viene respinto con flash errorMessage
        mvc.perform(post("/banco/richieste/{id}/annulla", req.getId()).with(csrf())
                        .with(asUser(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/richieste/" + req.getId()))
                .andExpect(flash().attribute("errorMessage", "La richiesta non può essere annullata nello stato corrente"));
    }

    @Test
    @DisplayName("US#29: annullamento OPT da IN_ATTESA ritira incarico PROPOSTO e blocca stati terminali")
    void optRequesterCancelsInAttesaAndCannotCancelTerminalState() throws Exception {
        ServiceRequest pending = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now());
        Assignment proposed = pending.assignTo(providerBId, Instant.now().plusSeconds(5));
        requestRepository.save(pending);

        mvc.perform(post("/richieste/{id}/annulla", pending.getId()).with(csrf())
                        .with(asUser(OPT_REQ_EMAIL, Role.OPT)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/richieste"))
                .andExpect(flash().attribute("successMessage", "Richiesta annullata"));

        ServiceRequest afterCancel = requestRepository.findById(pending.getId()).orElseThrow();
        assertThat(afterCancel.getStatus()).isEqualTo(RequestStatus.ANNULLATA);
        assertThat(afterCancel.findAssignment(proposed.getId()).orElseThrow().getStatus())
                .isEqualTo(AssignmentStatus.RITIRATO);

        mvc.perform(post("/richieste/{id}/annulla", pending.getId()).with(csrf())
                        .with(asUser(OPT_REQ_EMAIL, Role.OPT)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/richieste"))
                .andExpect(flash().attribute("errorMessage", "La richiesta non può essere annullata nello stato corrente"));
    }

    @Test
    @DisplayName("US#29 & QS#28: tentativo IDOR su annullamento richiesta altrui dà 404 identico a inesistente e log WARN")
    void idorAttemptOnOtherOptRequestCancelReturns404AndLogsWarn() throws Exception {
        ServiceRequest req = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now());
        requestRepository.save(req);

        MockHttpServletResponse crossUser = mvc.perform(post("/richieste/{id}/annulla", req.getId())
                        .with(csrf()).with(asUser(OPT_PROV_B_EMAIL, Role.OPT)))
                .andExpect(status().isNotFound())
                .andReturn().getResponse();

        MockHttpServletResponse missing = mvc.perform(post("/richieste/{id}/annulla", UUID.randomUUID())
                        .with(csrf()).with(asUser(OPT_PROV_B_EMAIL, Role.OPT)))
                .andExpect(status().isNotFound())
                .andReturn().getResponse();

        assertThat(crossUser.getStatus()).isEqualTo(missing.getStatus());
        assertThat(crossUser.getContentAsString()).isEqualTo(missing.getContentAsString());
        assertThat(requestRepository.findById(req.getId()).orElseThrow().getStatus())
                .isEqualTo(RequestStatus.IN_ATTESA);

        assertThat(logs.list)
                .anyMatch(e -> e.getLevel() == Level.WARN
                        && e.getFormattedMessage().contains("Accesso negato")
                        && e.getFormattedMessage().contains(providerBId.toString())
                        && e.getFormattedMessage().contains(req.getId().toString()))
                .anyMatch(e -> e.getLevel() == Level.INFO
                        && e.getFormattedMessage().contains("Risorsa inesistente"));
    }

    @Test
    @WithMockUser(username = OPT_REQ_EMAIL, roles = "OPT")
    @DisplayName("US#29 & ADR-021: cancelAsBanco rifiuta chiamate da ruolo non BANCO")
    void optCannotInvokeCancelAsBanco() {
        assertThatThrownBy(() -> requestService.cancelAsBanco(UUID.randomUUID().toString()))
                .isInstanceOf(AccessDeniedException.class);
    }
    @Test
    @DisplayName("US#39 & ADR-018: rifiuto motivato lato Banco aggiorna lo stato, ritira l'incarico proposto e notifica la OPT")
    void bancoRejectsRequestWithReasonAndOptSeesRejectionReasonAndBadge() throws Exception {
        ServiceRequest req = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, Instant.now());
        Assignment proposed = req.assignTo(providerBId, Instant.now().plusSeconds(5));
        requestRepository.save(req);

        assertThat(requestRepository.countUnseenByRequesterId(requesterId)).isEqualTo(0L);

        // Motivazione vuota: resta sulla vista di dettaglio mostrando l'errore di validazione
        mvc.perform(post("/banco/richieste/{id}/rifiuta", req.getId()).with(csrf())
                        .with(asUser(BANCO_EMAIL, Role.BANCO))
                        .param("reason", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("La motivazione del rifiuto è obbligatoria")));

        // Rifiuto valido con motivazione
        mvc.perform(post("/banco/richieste/{id}/rifiuta", req.getId()).with(csrf())
                        .with(asUser(BANCO_EMAIL, Role.BANCO))
                        .param("reason", "Documentazione ISEE incompleta"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/richieste/" + req.getId()))
                .andExpect(flash().attribute("successMessage", "Richiesta rifiutata"));

        ServiceRequest rejected = requestRepository.findById(req.getId()).orElseThrow();
        assertThat(rejected.getStatus()).isEqualTo(RequestStatus.RIFIUTATA);
        assertThat(rejected.getRejectionReason()).isEqualTo("Documentazione ISEE incompleta");
        assertThat(rejected.findAssignment(proposed.getId()).orElseThrow().getStatus())
                .isEqualTo(AssignmentStatus.RITIRATO);
        assertThat(requestRepository.countUnseenByRequesterId(requesterId)).isEqualTo(1L);

        // La OPT richiedente vede "Rifiutata" e la motivazione su /richieste, azzerando il badge
        mvc.perform(get("/richieste").with(asUser(OPT_REQ_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Rifiutata")))
                .andExpect(content().string(containsString("Documentazione ISEE incompleta")));

        assertThat(requestRepository.countUnseenByRequesterId(requesterId)).isEqualTo(0L);

        // Un secondo tentativo sullo stato RIFIUTATA viene bloccato con errorMessage
        mvc.perform(post("/banco/richieste/{id}/rifiuta", req.getId()).with(csrf())
                        .with(asUser(BANCO_EMAIL, Role.BANCO))
                        .param("reason", "Altro motivo"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/richieste/" + req.getId()))
                .andExpect(flash().attribute("errorMessage", "Solo le richieste in attesa possono essere rifiutate"));
    }
}
