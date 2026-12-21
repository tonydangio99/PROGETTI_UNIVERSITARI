package it.unina.picus;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import it.unina.picus.audit.api.AuditAction;
import it.unina.picus.audit.api.AuditEvent;
import it.unina.picus.audit.api.AuditLog;
import it.unina.picus.audit.api.AuditOutcome;
import it.unina.picus.audit.domain.AuditEventRepository;
import it.unina.picus.communications.application.CommunicationService;
import it.unina.picus.communications.domain.ReadReceipt;
import it.unina.picus.communications.domain.ReadReceiptRepository;
import it.unina.picus.communications.domain.ReceiptStatus;
import it.unina.picus.communications.domain.SelectionMode;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.mail.api.MailService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Quality scenario #28 (Sicurezza): isolamento dei dati tra OPT.
 * <p>
 * Utente A (OPT o Operatore) prova a leggere o modificare i dati di un altro utente B cambiando
 * l'identificativo nell'URL. Il test usa sicurezza, servizi e database reali (come gli altri test di
 * integrazione) e verifica le misure di risposta del quality scenario:
 * <ul>
 *   <li>100% dei tentativi non autorizzati respinti, su tutti gli endpoint che ricevono un id;</li>
 *   <li>risposta identica a quella di una risorsa inesistente (404, ADR-012);</li>
 *   <li>0 dati di B nella risposta e nessuna modifica allo stato di B;</li>
 *   <li>tentativo registrato nel log con utente, risorsa, esito e timestamp (WARN, mentre una risorsa
 *       inesistente è solo INFO e non conta per la soglia) e nel registro di audit (ADR-029);</li>
 *   <li>notifica all'amministratore del Banco dopo 5 tentativi in 10 minuti, una sola volta (ADR-029).</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OptDataIsolationQualityScenarioTest {

    private static final String SECRET_SUBJECT = "Riservato-Napoli-Oggetto-7731";
    private static final String SECRET_BODY = "Riservato-Napoli-Corpo-9482";
    private static final String OPT_B_NAME = "OPT San Vincenzo Napoli QS28";

    @Autowired MockMvc mvc;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;
    @Autowired CommunicationService communicationService;
    @Autowired ReadReceiptRepository receipts;
    @Autowired AuditEventRepository auditEvents;
    @Autowired AuditLog auditLog;

    /** L'email di avviso parte dopo il commit: qui si verifica solo che venga chiesta, e quante volte. */
    @MockitoBean MailService mailService;

    @Value("${picus.security.alert-email}") String alertEmail;

    // The H2 database is shared with the other @SpringBootTest classes: the emails are used only here.
    private static final String OPT_A = "qs28.aversa@opt.it";
    private static final String OPT_B = "qs28.napoli@opt.it";
    private static final String OPERATORE_A = "qs28.rossi@operatore.it";
    private static final String BANCO = "qs28.banco@picus.it";

    private UUID optAId;
    private UUID optBId;
    private UUID communicationOfB;

    private ListAppender<ILoggingEvent> logs;
    private Logger serviceLogger;

    @BeforeEach
    void usersAndPrivateCommunicationOfB() {
        identityService.registerUser(BANCO, "password", Role.BANCO);
        // For OPT and Operatori the Recipient takes the id of the UserAccount (ADR-005).
        optAId = registerRecipient(OPT_A, "OPT Caritas Aversa QS28", Role.OPT, RecipientType.OPT);
        optBId = registerRecipient(OPT_B, OPT_B_NAME, Role.OPT, RecipientType.OPT);
        registerRecipient(OPERATORE_A, "Dr. Marco Rossi QS28", Role.OPERATORE, RecipientType.OPERATORE);

        // The Banco sends a communication that only OPT B receives.
        // send() does not read the current user, so no security context is needed to seed the data.
        communicationOfB = communicationService.send(SECRET_SUBJECT, SECRET_BODY, SelectionMode.SINGLE_USER, optBId);

        serviceLogger = (Logger) LoggerFactory.getLogger(CommunicationService.class);
        logs = new ListAppender<>();
        logs.start();
        serviceLogger.addAppender(logs);
        serviceLogger.setLevel(Level.INFO);
    }

    @AfterEach
    void detachLogAppender() {
        serviceLogger.detachAppender(logs);
        serviceLogger.setLevel(null); // back to the level inherited from the root logger
    }

    private UUID registerRecipient(String email, String name, Role role, RecipientType type) {
        UUID id = identityService.registerUser(email, "password", role);
        recipients.save(new Recipient(id, name, type, "Napoli (NA)", email, null, Set.of(), true));
        return id;
    }

    private static RequestPostProcessor asUser(String email, Role role) {
        return user(email).roles(role.name());
    }

    // ------------------------------------------------------------------------------------------
    // Risposta: 404 uniforme, 0 dati di B, nessuna modifica
    // ------------------------------------------------------------------------------------------

    @ParameterizedTest(name = "{0} cannot open the communication of OPT B")
    @DisplayName("QS#28: another user's communication gives the same 404 as a missing one, with no data")
    @EnumSource(value = Role.class, names = {"OPT", "OPERATORE"})
    void qs28_otherUsersCommunication_isIndistinguishableFromAMissingOne(Role role) throws Exception {
        String attacker = role == Role.OPT ? OPT_A : OPERATORE_A;

        MockHttpServletResponse notYours = mvc.perform(get("/comunicazioni/{id}", communicationOfB)
                        .with(asUser(attacker, role)))
                .andExpect(status().isNotFound())
                .andReturn().getResponse();

        MockHttpServletResponse missing = mvc.perform(get("/comunicazioni/{id}", UUID.randomUUID())
                        .with(asUser(attacker, role)))
                .andExpect(status().isNotFound())
                .andReturn().getResponse();

        // Nothing in the response tells "exists but is not yours" from "does not exist" (ADR-012).
        assertThat(notYours.getStatus()).isEqualTo(missing.getStatus());
        assertThat(notYours.getContentType()).isEqualTo(missing.getContentType());
        assertThat(notYours.getContentAsString()).isEqualTo(missing.getContentAsString());
        assertThat(notYours.getErrorMessage()).isEqualTo(missing.getErrorMessage());
        assertThat(notYours.getHeaderNames()).containsExactlyInAnyOrderElementsOf(missing.getHeaderNames());

        // 0 data of B in the response, in the body and in the headers.
        assertNoDataOfB(notYours);
    }

    @ParameterizedTest(name = "id \"{0}\"")
    @DisplayName("QS#28: a manipulated id gets the same 404, not a 400 or a 500")
    @ValueSource(strings = {"not-a-uuid", "00000000-0000-0000-0000-000000000000", "1 OR 1=1"})
    void qs28_manipulatedIds_giveTheSame404(String manipulatedId) throws Exception {
        // URI variable, so that MockMvc encodes the value like a browser would.
        mvc.perform(get("/comunicazioni/{id}", manipulatedId).with(asUser(OPT_A, Role.OPT)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("QS#28: the attempt does not change the state of B's communication")
    void qs28_attemptDoesNotMarkBsCommunicationAsRead() throws Exception {
        mvc.perform(get("/comunicazioni/{id}", communicationOfB).with(asUser(OPT_A, Role.OPT)))
                .andExpect(status().isNotFound());

        ReadReceipt receiptOfB = receipts.findByCommunicationIdAndRecipientId(communicationOfB, optBId).orElseThrow();
        assertThat(receiptOfB.getStatus()).isEqualTo(ReceiptStatus.NON_LETTO);
        assertThat(receiptOfB.getReadAt()).isNull();
        // A has no receipt for it either: nothing was created for A.
        assertThat(receipts.findByCommunicationIdAndRecipientId(communicationOfB, optAId)).isEmpty();
    }

    @Test
    @DisplayName("QS#28: B can still open its own communication (the check does not block the owner)")
    void qs28_ownerStillReadsItsOwnCommunication() throws Exception {
        mvc.perform(get("/comunicazioni/{id}", communicationOfB).with(asUser(OPT_B, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(SECRET_SUBJECT)));
    }

    @Test
    @DisplayName("QS#28: A's inbox never lists or shows B's communications")
    void qs28_inboxOfAContainsNothingOfB() throws Exception {
        mvc.perform(get("/comunicazioni").with(asUser(OPT_A, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(SECRET_SUBJECT))))
                .andExpect(content().string(not(containsString(SECRET_BODY))))
                .andExpect(content().string(not(containsString(communicationOfB.toString()))))
                .andExpect(content().string(not(containsString(OPT_B_NAME))))
                .andExpect(content().string(not(containsString(OPT_B))));
    }

    // ------------------------------------------------------------------------------------------
    // 100% dei tentativi respinti su tutti gli endpoint che ricevono un id
    // ------------------------------------------------------------------------------------------

    /** Everything under /banco/** is protected by one rule (ADR-008): OPT and Operatori get 403. */
    @ParameterizedTest(name = "{0} gets 403 on every Banco-only read endpoint")
    @DisplayName("QS#28: OPT and Operatori cannot read other users' data through the Banco pages")
    @EnumSource(value = Role.class, names = {"OPT", "OPERATORE"})
    void qs28_bancoReadEndpointsAreForbiddenToOptAndOperatori(Role role) throws Exception {
        String attacker = role == Role.OPT ? OPT_A : OPERATORE_A;
        List<String> urls = List.of(
                "/banco/comunicazioni/" + communicationOfB,   // communications: B's message and its recipients
                "/banco/comunicazioni",                        // communications: every sent message
                "/banco/comunicazioni/nuova",                  // communications: list of all OPT and Operatori
                "/banco/erogatori",                            // organizations: name, city, email, phone of every OPT
                "/banco/erogatori?q=Napoli",                   // organizations: free-text search
                "/banco/erogatori?measureId=" + UUID.randomUUID()); // organizations: filter by measure id

        for (String url : urls) {
            MockHttpServletResponse response = mvc.perform(get(url).with(asUser(attacker, role)))
                    .andReturn().getResponse();
            assertThat(response.getStatus()).as("GET %s as %s", url, role).isEqualTo(404);
            assertNoDataOfB(response);
        }
    }

    @ParameterizedTest(name = "{0} gets 403 on every Banco-only write endpoint")
    @DisplayName("QS#28: OPT and Operatori cannot modify anything through the Banco pages")
    @EnumSource(value = Role.class, names = {"OPT", "OPERATORE"})
    void qs28_bancoWriteEndpointsAreForbiddenToOptAndOperatori(Role role) throws Exception {
        String attacker = role == Role.OPT ? OPT_A : OPERATORE_A;
        UUID someMeasure = UUID.randomUUID();
        int sentBefore = communicationService.getAllSentCommunications().size();

        List<MockHttpServletRequestBuilder> writes = List.of(
                post("/banco/comunicazioni")
                        .param("subject", "Falso").param("body", "Falso").param("mode", "ALL_USERS"),
                post("/banco/catalogo")
                        .param("name", "Manomissione").param("category", "X").param("description", "Y"),
                post("/banco/catalogo/{id}/edit", someMeasure)
                        .param("name", "Manomissione").param("category", "X").param("description", "Y"),
                post("/banco/catalogo/{id}/deactivate", someMeasure));

        for (int i = 0; i < writes.size(); i++) {
            MockHttpServletResponse response = mvc.perform(writes.get(i).with(asUser(attacker, role)).with(csrf()))
                    .andReturn().getResponse();
            assertThat(response.getStatus()).as("write endpoint #%s as %s", i + 1, role).isEqualTo(404);
        }
        // Nothing was created: the forbidden "send" did not add a communication.
        assertThat(communicationService.getAllSentCommunications()).hasSize(sentBefore);
    }

    @Test
    @DisplayName("QS#28: the Banco still sees the data (the 403 above comes from the role, not from empty pages)")
    void qs28_bancoStillSeesTheData() throws Exception {
        mvc.perform(get("/banco/erogatori").with(asUser(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(OPT_B_NAME)));
        mvc.perform(get("/banco/comunicazioni/{id}", communicationOfB).with(asUser(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(SECRET_SUBJECT)));
    }

    @Test
    @DisplayName("QS#28: an unauthenticated visitor gets no data and is sent to the login")
    void qs28_unauthenticatedVisitorGetsNothing() throws Exception {
        for (String url : List.of("/comunicazioni/" + communicationOfB,
                "/banco/comunicazioni/" + communicationOfB)) {
            MockHttpServletResponse response = mvc.perform(get(url))
                    .andExpect(status().is3xxRedirection())
                    .andReturn().getResponse();
            assertThat(response.getRedirectedUrl()).endsWith("/login");
            assertNoDataOfB(response);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Registrazione del tentativo (utente, risorsa, esito, timestamp)
    // ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("QS#28: a denied attempt is logged as WARN with user, resource and timestamp, and no content")
    void qs28_deniedAttemptIsLoggedAsWarn() throws Exception {
        Instant before = Instant.now();

        mvc.perform(get("/comunicazioni/{id}", communicationOfB).with(asUser(OPT_A, Role.OPT)))
                .andExpect(status().isNotFound());

        List<ILoggingEvent> warnings = logs.list.stream().filter(e -> e.getLevel() == Level.WARN).toList();
        assertThat(warnings).hasSize(1);
        ILoggingEvent event = warnings.get(0);
        assertThat(event.getFormattedMessage())
                .contains("Accesso negato")
                .contains(optAId.toString())            // utente
                .contains(communicationOfB.toString()); // risorsa
        assertThat(Instant.ofEpochMilli(event.getTimeStamp()))   // timestamp
                .isBetween(before.minusMillis(1), Instant.now().plusMillis(1));
        // The log never carries the content of the communication.
        assertThat(event.getFormattedMessage()).doesNotContain(SECRET_SUBJECT).doesNotContain(SECRET_BODY);
    }

    @Test
    @DisplayName("QS#28: a missing resource is only INFO, so it does not count for the 5-attempt threshold")
    void qs28_missingResourceIsInfoNotWarn() throws Exception {
        UUID missingId = UUID.randomUUID();

        mvc.perform(get("/comunicazioni/{id}", missingId).with(asUser(OPT_A, Role.OPT)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/comunicazioni/not-a-uuid").with(asUser(OPT_A, Role.OPT)))
                .andExpect(status().isNotFound());

        assertThat(logs.list)
                .noneMatch(e -> e.getLevel() == Level.WARN)
                .anyMatch(e -> e.getLevel() == Level.INFO
                        && e.getFormattedMessage().contains("Risorsa inesistente")
                        && e.getFormattedMessage().contains(missingId.toString()));
    }

    @Test
    @DisplayName("QS#28: every repeated attempt is logged (5 attempts, 5 WARN), always with the same 404")
    void qs28_repeatedAttemptsAreAllLogged() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(get("/comunicazioni/{id}", communicationOfB).with(asUser(OPT_A, Role.OPT)))
                    .andExpect(status().isNotFound());
        }

        assertThat(logs.list.stream().filter(e -> e.getLevel() == Level.WARN)).hasSize(5);
    }

    @Test
    @DisplayName("QS#28 + ADR-029: a denied attempt is saved in the audit log with user, resource, outcome and time")
    void qs28_deniedAttemptIsSavedInTheAuditLog() throws Exception {
        Instant before = Instant.now();

        mvc.perform(get("/comunicazioni/{id}", communicationOfB).with(asUser(OPT_A, Role.OPT)))
                .andExpect(status().isNotFound());

        // Salvato in una transazione separata: c'è anche se la richiesta è finita con il 404 (ADR-029).
        List<AuditEvent> events = auditEvents.findByActor(optAId);
        assertThat(events).hasSize(1);
        AuditEvent event = events.get(0);
        assertThat(event.action()).isEqualTo(AuditAction.ACCESS_DENIED);       // azione
        assertThat(event.resourceType()).isEqualTo("COMMUNICATION");           // risorsa
        assertThat(event.resourceId()).isEqualTo(communicationOfB);
        assertThat(event.outcome()).isEqualTo(AuditOutcome.DENIED);            // esito
        assertThat(event.occurredAt()).isBetween(before.minusMillis(1), Instant.now().plusMillis(1)); // timestamp
    }

    @Test
    @DisplayName("QS#28 + ADR-029: a missing resource is not an attack and is not saved in the audit log")
    void qs28_missingResourceIsNotSavedInTheAuditLog() throws Exception {
        mvc.perform(get("/comunicazioni/{id}", UUID.randomUUID()).with(asUser(OPT_A, Role.OPT)))
                .andExpect(status().isNotFound());

        assertThat(auditEvents.findByActor(optAId)).isEmpty();
    }

    // ------------------------------------------------------------------------------------------
    // Notifica all'amministratore del Banco dopo 5 tentativi in 10 minuti (ADR-029)
    // ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("QS#28: the Banco administrator is notified after 5 denied attempts in 10 minutes, only once")
    void qs28_adminIsNotifiedAfterFiveDeniedAttemptsInTenMinutes() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(get("/comunicazioni/{id}", communicationOfB).with(asUser(OPT_A, Role.OPT)))
                    .andExpect(status().isNotFound());
        }

        assertThat(countOfA(AuditAction.ACCESS_DENIED)).isEqualTo(5);
        assertThat(countOfA(AuditAction.SECURITY_ALERT_SENT)).isEqualTo(1);
        verify(mailService, times(1)).send(eq(alertEmail), eq("security-alert"), argThat(alertAbout(optAId, 5)));

        // Un sesto tentativo nello stesso intervallo non manda un secondo avviso.
        mvc.perform(get("/comunicazioni/{id}", communicationOfB).with(asUser(OPT_A, Role.OPT)))
                .andExpect(status().isNotFound());

        assertThat(countOfA(AuditAction.ACCESS_DENIED)).isEqualTo(6);
        assertThat(countOfA(AuditAction.SECURITY_ALERT_SENT)).isEqualTo(1);
        verify(mailService, times(1)).send(eq(alertEmail), eq("security-alert"), any());
    }

    @Test
    @DisplayName("QS#28: 4 denied attempts do not notify the Banco")
    void qs28_fourAttemptsDoNotNotify() throws Exception {
        for (int i = 0; i < 4; i++) {
            mvc.perform(get("/comunicazioni/{id}", communicationOfB).with(asUser(OPT_A, Role.OPT)))
                    .andExpect(status().isNotFound());
        }

        assertThat(countOfA(AuditAction.ACCESS_DENIED)).isEqualTo(4);
        assertThat(countOfA(AuditAction.SECURITY_ALERT_SENT)).isZero();
        verify(mailService, never()).send(any(), eq("security-alert"), any());
    }

    @Test
    @DisplayName("QS#28: 5 denied attempts spread over more than 10 minutes do not notify the Banco")
    void qs28_attemptsSpreadOverMoreThanTenMinutesDoNotNotify() throws Exception {
        // 4 tentativi di 11 minuti fa, fuori dall'intervallo di 10 minuti...
        Instant elevenMinutesAgo = Instant.now().minus(11, ChronoUnit.MINUTES);
        for (int i = 0; i < 4; i++) {
            auditLog.record(new AuditEvent(UUID.randomUUID(), elevenMinutesAgo.plusSeconds(i), optAId,
                    AuditAction.ACCESS_DENIED, "COMMUNICATION", communicationOfB, AuditOutcome.DENIED));
        }
        // ...e il quinto adesso.
        mvc.perform(get("/comunicazioni/{id}", communicationOfB).with(asUser(OPT_A, Role.OPT)))
                .andExpect(status().isNotFound());

        assertThat(countOfA(AuditAction.ACCESS_DENIED)).isEqualTo(5);
        assertThat(countOfA(AuditAction.SECURITY_ALERT_SENT)).isZero();
        verify(mailService, never()).send(any(), eq("security-alert"), any());
    }

    @Test
    @DisplayName("QS#28 + ADR-029: the Banco sees the alert in /banco/sicurezza, OPT and Operatori do not")
    void qs28_alertIsListedInTheBancoSecurityPage() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(get("/comunicazioni/{id}", communicationOfB).with(asUser(OPT_A, Role.OPT)))
                    .andExpect(status().isNotFound());
        }

        mvc.perform(get("/banco/sicurezza").with(asUser(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Avvisi di sicurezza")))
                .andExpect(content().string(containsString(optAId.toString())));

        mvc.perform(get("/banco/sicurezza").with(asUser(OPT_A, Role.OPT)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/sicurezza").with(asUser(OPERATORE_A, Role.OPERATORE)))
                .andExpect(status().isNotFound());
    }

    private long countOfA(AuditAction action) {
        return auditEvents.findByActor(optAId).stream().filter(e -> e.action() == action).count();
    }

    /** L'email contiene solo id dell'utente, numero di tentativi e intervallo: niente dati di B. */
    private static org.mockito.ArgumentMatcher<Map<String, Object>> alertAbout(UUID actorId, long attempts) {
        return model -> model != null
                && actorId.toString().equals(model.get("actorId"))
                && Long.valueOf(attempts).equals(model.get("attempts"))
                && Long.valueOf(10).equals(model.get("windowMinutes"))
                && !model.toString().contains(SECRET_SUBJECT)
                && !model.toString().contains(SECRET_BODY);
    }

    // ------------------------------------------------------------------------------------------

    private void assertNoDataOfB(MockHttpServletResponse response) throws Exception {
        String everything = response.getContentAsString() + " " + response.getHeaderNames().stream()
                .map(h -> h + "=" + response.getHeaders(h)).toList()
                + " " + response.getRedirectedUrl();
        assertThat(everything)
                .doesNotContain(SECRET_SUBJECT)
                .doesNotContain(SECRET_BODY)
                .doesNotContain(OPT_B_NAME)
                .doesNotContain(optBId.toString())
                .doesNotContain(OPT_B);
    }
}
