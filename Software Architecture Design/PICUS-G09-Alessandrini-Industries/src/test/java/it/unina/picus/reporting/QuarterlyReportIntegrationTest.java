package it.unina.picus.reporting;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.reporting.application.QuarterlyReportService;
import it.unina.picus.reporting.domain.ReportingPeriod;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US#37 end to end, with the access rules of ADR-028 and the encryption of ADR-027.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class QuarterlyReportIntegrationTest {

    private static final String OPERATORE = "rossi.report@picus.it";
    private static final String OTHER_OPERATORE = "bianchi.report@picus.it";
    private static final String OPT = "opt.report@picus.it";
    private static final String BANCO = "banco.report@picus.it";

    @Autowired MockMvc mvc;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;
    @Autowired EntityManager entityManager;

    // Fixed clock at 10/01/2027 (see FixedClockConfig): inside the submission window of Q4 2026.
    private final String currentPeriod = "2026-Q4";

    private ListAppender<ILoggingEvent> logs;
    private Logger serviceLogger;

    @BeforeEach
    void setUp() {
        identityService.registerUser(BANCO, "password", Role.BANCO);
        register(OPERATORE, Role.OPERATORE, RecipientType.OPERATORE);
        register(OTHER_OPERATORE, Role.OPERATORE, RecipientType.OPERATORE);
        register(OPT, Role.OPT, RecipientType.OPT);

        serviceLogger = (Logger) LoggerFactory.getLogger(QuarterlyReportService.class);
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

    private void register(String email, Role role, RecipientType type) {
        UUID id = identityService.registerUser(email, "password", role);
        recipients.save(new Recipient(id, email, type, "Napoli (NA)", email, null, Set.of(), true));
    }

    private static RequestPostProcessor as(String email, Role role) {
        return user(email).roles(role.name());
    }

    private String createDraft(String email) throws Exception {
        String location = mvc.perform(post("/schede/nuova").param("periodo", currentPeriod)
                        .with(csrf()).with(as(email, Role.OPERATORE)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/schede/*/sezioni/1"))
                .andReturn().getResponse().getRedirectedUrl();
        return location.split("/")[2];
    }

    private MockHttpServletRequestBuilder section(String id, int n) {
        return post("/schede/{id}/sezioni/{n}", id, n).with(csrf()).with(as(OPERATORE, Role.OPERATORE));
    }

    private void fillAllSections(String id) throws Exception {
        mvc.perform(section(id, 1).param("firstName", "Mario").param("lastName", "Rossi")
                        .param("birthPlace", "Napoli").param("birthDate", "1980-01-01")
                        .param("fiscalCode", "RSSMRA80A01F839W"))
                .andExpect(redirectedUrl("/schede/" + id + "/sezioni/2"));
        mvc.perform(section(id, 2).param("operatorType", "PSICOLOGO").param("contractType", "CO_CO_CO")
                        .param("level", "D2"))
                .andExpect(redirectedUrl("/schede/" + id + "/sezioni/3"));
        mvc.perform(section(id, 3).param("hourlyCost", "18.50").param("hours", "120"))
                .andExpect(redirectedUrl("/schede/" + id + "/sezioni/4"));
        mvc.perform(section(id, 4).param("households", "8").param("beneficiaries", "20")
                        .param("women", "12").param("men", "8")
                        .param("under18", "5").param("from18to29", "5").param("from30to64", "6").param("over64", "4")
                        .param("withDisabilities", "2").param("thirdCountryNationals", "3")
                        .param("foreignersAndMinorities", "3").param("homeless", "1"))
                .andExpect(redirectedUrl("/schede/" + id + "/sezioni/5"));
        mvc.perform(section(id, 5).param("householdsToPublicServices", "4").param("householdsToPrivateServices", "2"))
                .andExpect(redirectedUrl("/schede/" + id + "/riepilogo"));
    }

    // US#37 BDD scenario: complete report, "Invia", confirmation and receipt.
    @Test
    void operatoreFillsInAndSubmitsTheReport() throws Exception {
        String id = createDraft(OPERATORE);
        fillAllSections(id);

        mvc.perform(get("/schede/{id}/riepilogo", id).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("RSSMRA80A01F839W")))
                .andExpect(content().string(not(containsString("Prima di inviare correggi"))));

        mvc.perform(post("/schede/{id}/invia", id).param("conferma", "true")
                        .with(csrf()).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(redirectedUrl("/schede/" + id + "/ricevuta"));

        mvc.perform(get("/schede/{id}/ricevuta", id).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(currentPeriod + "-")))
                .andExpect(content().string(containsString("In attesa di valutazione")));

        // A submitted report cannot be changed: the section goes to the receipt and nothing is saved.
        mvc.perform(section(id, 3).param("hourlyCost", "99").param("hours", "1"))
                .andExpect(redirectedUrl("/schede/" + id + "/ricevuta"));
        mvc.perform(get("/schede/{id}/ricevuta", id).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(content().string(containsString("120")));
    }

    // AC3: no submission with missing fields; the summary lists them.
    @Test
    void incompleteReportIsNotSubmitted() throws Exception {
        String id = createDraft(OPERATORE);

        mvc.perform(post("/schede/{id}/invia", id).param("conferma", "true")
                        .with(csrf()).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(redirectedUrl("/schede/" + id + "/riepilogo"));

        mvc.perform(get("/schede/{id}/riepilogo", id).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(content().string(containsString("Prima di inviare correggi")))
                .andExpect(content().string(containsString("Inserisci il codice fiscale")));
        mvc.perform(get("/schede").with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(content().string(containsString("Bozza")));
    }

    // ADR-026: with htmx the section is saved and returned with the inconsistency next to the total.
    @Test
    void htmxChangeSavesTheDraftAndShowsTheInconsistency() throws Exception {
        String id = createDraft(OPERATORE);

        mvc.perform(section(id, 4).header("HX-Request", "true")
                        .param("beneficiaries", "20").param("women", "10").param("men", "8"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"rep-section-4\"")))
                .andExpect(content().string(not(containsString("<html"))))
                .andExpect(content().string(containsString("La somma di donne e uomini è 18, il numero di destinatari finali è 20")));

        // The draft was saved anyway and is found again from another device.
        mvc.perform(get("/schede/{id}/sezioni/4", id).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(content().string(containsString("value=\"10\"")))
                .andExpect(content().string(containsString("La somma di donne e uomini è 18")));
    }

    // Stacked page: all five blocks are in the page, the ones after the requested
    // section start hidden, and "Continua" (no JavaScript) redirects to the next
    // section, whose block is then revealed below the previous ones.
    @Test
    void sectionsAreStackedAndOnlyTheRequestedOnesAreRevealed() throws Exception {
        String id = createDraft(OPERATORE);

        String firstPage = mvc.perform(get("/schede/{id}/sezioni/1", id).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(firstPage).contains("id=\"rep-section-1\"", "id=\"rep-section-5\"")
                .contains("1. Dati anagrafici", "5. Rete dei servizi")
                .containsPattern("(?s)<section[^>]*id=\"rep-section-2\"[^>]*hidden");
        assertThat(firstPage).containsPattern("(?s)<section[^>]*id=\"rep-section-1\"[^>]*>");
        assertThat(sectionTag(firstPage, 1)).doesNotContain("hidden");

        String thirdPage = mvc.perform(get("/schede/{id}/sezioni/3", id).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(sectionTag(thirdPage, 3)).doesNotContain("hidden");
        assertThat(sectionTag(thirdPage, 4)).contains("hidden");

        // "Continua" with fields still missing does not advance: the page comes back
        // with the missing fields named, and the next section stays hidden.
        mvc.perform(section(id, 1).param("firstName", "Mario"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Inserisci il cognome")))
                .andExpect(content().string(containsString("data-section-complete=\"false\"")));
    }

    // Stepper (visual only, never a link) and the "Continua" gate on a complete
    // section submitted the normal way: it still redirects to the next section.
    @Test
    void stepperIsInformationalAndCompleteSectionStillAdvances() throws Exception {
        String id = createDraft(OPERATORE);

        String page = mvc.perform(get("/schede/{id}/sezioni/1", id).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("rep-step-dot")))
                .andExpect(content().string(containsString("rep-step-title")))
                .andExpect(content().string(not(containsString("rep-step-num"))))
                .andReturn().getResponse().getContentAsString();
        // No step links to a section page any more.
        assertThat(page).doesNotContain("href=\"/schede/" + id + "/sezioni/");

        mvc.perform(section(id, 1).param("firstName", "Mario").param("lastName", "Rossi")
                        .param("birthPlace", "Napoli").param("birthDate", "1980-01-01")
                        .param("fiscalCode", "RSSMRA80A01F839W"))
                .andExpect(redirectedUrl("/schede/" + id + "/sezioni/2"));

        // Via htmx, a "Continua" submit on an incomplete section returns its block
        // marked incomplete, so the page script keeps the next section hidden.
        mvc.perform(section(id, 3).header("HX-Request", "true").param("nav", "next")
                        .param("hourlyCost", "18.50"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-section-complete=\"false\"")))
                .andExpect(content().string(containsString("Inserisci le ore prestate nel trimestre")));

        // And a complete one is marked complete.
        mvc.perform(section(id, 3).header("HX-Request", "true").param("nav", "next")
                        .param("hourlyCost", "18.50").param("hours", "120"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-section-complete=\"true\"")));
    }

    private static String sectionTag(String html, int n) {
        var matcher = java.util.regex.Pattern.compile("<section[^>]*id=\"rep-section-" + n + "\"[^>]*>")
                .matcher(html);
        assertThat(matcher.find()).as("block %s present", n).isTrue();
        return matcher.group();
    }

    // ADR-026: a new draft's first section is prefilled from the Operatore's profile.
    @Test
    void firstSectionIsPrefilledFromOperatorProfile() throws Exception {
        String email = "giulia.prefill@picus.it";
        UUID userId = identityService.registerUser(email, "password", Role.OPERATORE);
        recipients.save(Recipient.createOperatore(userId, "Dott.ssa Giulia Ferrara",
                OperatorCategory.INTERNO_BANCO, "Giulia", "Ferrara", "F", "Salerno (SA)",
                LocalDate.of(1992, 5, 18), "FRRGLI92E58H703N", "IT26X0542811101000000000005",
                "Salerno (SA)", "065116", "Corso Vittorio Emanuele 102, 84121 Salerno (SA)", email));

        String location = mvc.perform(post("/schede/nuova").param("periodo", currentPeriod)
                        .with(csrf()).with(as(email, Role.OPERATORE)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/schede/*/sezioni/1"))
                .andReturn().getResponse().getRedirectedUrl();
        String reportId = location.split("/")[2];

        // The fiscal code is valid (checksums match), so section 1 is complete as-is.
        mvc.perform(get("/schede/{id}/sezioni/1", reportId).with(as(email, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"Giulia\"")))
                .andExpect(content().string(containsString("value=\"Ferrara\"")))
                .andExpect(content().string(containsString("value=\"Salerno (SA)\"")))
                .andExpect(content().string(containsString("value=\"1992-05-18\"")))
                .andExpect(content().string(containsString("value=\"FRRGLI92E58H703N\"")))
                .andExpect(content().string(containsString("data-section-complete=\"true\"")))
                .andExpect(content().string(not(containsString("Il codice fiscale non è valido"))));
    }

    @Test
    void lettersInANumberFieldShowAMessageInItalian() throws Exception {
        String id = createDraft(OPERATORE);

        mvc.perform(section(id, 3).param("hourlyCost", "abc").param("hours", "10"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Inserisci un importo")));
    }

    // ADR-025: one report per Operatore and quarter.
    @Test
    void secondDraftOfTheSamePeriodReturnsTheFirst() throws Exception {
        assertThat(createDraft(OPERATORE)).isEqualTo(createDraft(OPERATORE));
    }

    // ADR-027: personal data and hourly cost are not readable in the database.
    @Test
    void personalDataAreEncryptedInTheDatabase() throws Exception {
        String id = createDraft(OPERATORE);
        fillAllSections(id);
        entityManager.flush();

        Object[] row = (Object[]) entityManager.createNativeQuery(
                        "select fiscal_code, last_name, hourly_cost from quarterly_reports where id = :id")
                .setParameter("id", UUID.fromString(id))
                .getSingleResult();

        for (Object column : row) {
            assertThat((String) column).startsWith("v1:");
        }
        assertThat((String) row[0]).doesNotContain("RSSMRA");
        assertThat((String) row[2]).doesNotContain("18.5");
    }

    // ADR-028 / QS#28: report of another Operatore = 404, like a missing one, with a WARN.
    @Test
    void anotherOperatoreGets404WithWarn() throws Exception {
        String id = createDraft(OPERATORE);

        mvc.perform(get("/schede/{id}/sezioni/1", id).with(as(OTHER_OPERATORE, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/schede/{id}/ricevuta", UUID.randomUUID()).with(as(OTHER_OPERATORE, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/schede/{id}/invia", id).param("conferma", "true")
                        .with(csrf()).with(as(OTHER_OPERATORE, Role.OPERATORE)))
                .andExpect(status().isNotFound());

        assertThat(logs.list).filteredOn(e -> e.getLevel() == Level.WARN)
                .extracting(ILoggingEvent::getFormattedMessage)
                .allMatch(m -> m.contains("reportId=" + id))
                .hasSize(2);
        assertThat(logs.list).filteredOn(e -> e.getLevel() == Level.INFO)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(m -> m.startsWith("Risorsa inesistente"));
    }

    // AC1 and ADR-028: only the Operatore reaches /schede; the others get 404, not 403.
    @Test
    void optAndBancoGet404OnSchede() throws Exception {
        String id = createDraft(OPERATORE);

        mvc.perform(get("/schede").with(as(OPT, Role.OPT))).andExpect(status().isNotFound());
        mvc.perform(get("/schede/{id}/riepilogo", id).with(as(OPT, Role.OPT))).andExpect(status().isNotFound());
        mvc.perform(get("/schede").with(as(BANCO, Role.BANCO))).andExpect(status().isNotFound());
        mvc.perform(post("/schede/nuova").param("periodo", currentPeriod).with(csrf()).with(as(OPT, Role.OPT)))
                .andExpect(status().isNotFound());
    }

    @Test
    void closedPeriodCannotBeStarted() throws Exception {
        mvc.perform(post("/schede/nuova").param("periodo", "2020-Q1")
                        .with(csrf()).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(redirectedUrl("/schede"));
    }

    // Submission window: with the clock fixed at 10/01/2027 a draft of the current quarter
    // (2027-Q1) can be compiled but not yet sent; sending opens on 01/04/2027.
    @Test
    void draftOfCurrentQuarterCannotBeSubmittedBeforeTheQuarterEnds() throws Exception {
        String location = mvc.perform(post("/schede/nuova").param("periodo", "2027-Q1")
                        .with(csrf()).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        String id = location.split("/")[2];

        mvc.perform(post("/schede/{id}/invia", id).param("conferma", "true")
                        .with(csrf()).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(redirectedUrl("/schede/" + id + "/riepilogo"))
                .andExpect(flash().attribute("errorMessage",
                        containsString("potrà essere inviata dal 01/04/2027 al 15/04/2027")));

        mvc.perform(get("/schede/{id}/riepilogo", id).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("01/04/2027")))
                .andExpect(content().string(containsString("15/04/2027")));
    }

    @TestConfiguration
    static class FixedClockConfig {
        @Bean(name = "fixedReportingClock")
        @Primary
        Clock fixedReportingClock() {
            return Clock.fixed(Instant.parse("2027-01-10T09:00:00Z"), ZoneId.of("Europe/Rome"));
        }
    }
}
