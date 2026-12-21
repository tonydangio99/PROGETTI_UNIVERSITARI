package it.unina.picus.reporting;

import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.reporting.domain.OptAgeCounts;
import it.unina.picus.reporting.domain.OptMeasureCount;
import it.unina.picus.reporting.domain.OptQuarterlyReport;
import it.unina.picus.reporting.domain.OptQuarterlyReportRepository;
import it.unina.picus.reporting.domain.OptReportStatus;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US#143 end to end (ADR-034): the OPT compiles the totals per declared measure, saves a
 * draft, submits it and gets a receipt; access is limited to the owning OPT (404 for others).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OptQuarterlyReportIntegrationTest {

    private static final String OPT = "opt uno.report@picus.it";
    private static final String OTHER_OPT = "opt due.report@picus.it";
    private static final String NO_MEASURES_OPT = "opt vuota.report@picus.it";
    private static final String OPERATORE = "operatore.report@picus.it";
    private static final String BANCO = "banco.report@picus.it";

    @Autowired MockMvc mvc;
    @Autowired CatalogService catalogService;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;
    @Autowired OptQuarterlyReportRepository reports;

    private final String currentPeriod = ReportingPeriod.containing(LocalDate.now(ZoneId.of("Europe/Rome"))).code();

    private UUID psicologico;
    private UUID legale;

    @BeforeEach
    void setUp() {
        psicologico = catalogService.addMeasure("Supporto Psicologico", "Salute e Benessere", "Colloqui di supporto.");
        legale = catalogService.addMeasure("Tutela legale", "Tutela Diritti e Finanza", "Consulenza legale.");
        identityService.registerUser(BANCO, "password", Role.BANCO);
        registerOpt(OPT, "OPT Uno Report", Set.of(psicologico, legale));
        registerOpt(OTHER_OPT, "OPT Due Report", Set.of(psicologico));
        registerOpt(NO_MEASURES_OPT, "OPT Vuota Report", Set.of());
        UUID operatoreId = identityService.registerUser(OPERATORE, "password", Role.OPERATORE);
        recipients.save(new Recipient(operatoreId, OPERATORE, RecipientType.OPERATORE,
                "Napoli (NA)", OPERATORE, null, Set.of(), true));
    }

    private void registerOpt(String email, String name, Set<UUID> measures) {
        UUID id = identityService.registerUser(email, "password", Role.OPT);
        recipients.save(new Recipient(id, name, RecipientType.OPT, "Napoli (NA)", email, null, measures, Set.of(), true));
    }

    private static RequestPostProcessor as(String email, Role role) {
        return user(email).roles(role.name());
    }

    private String createDraft(String email) throws Exception {
        String location = mvc.perform(post("/opt/report-trimestrali/nuova").param("periodo", currentPeriod)
                        .with(csrf()).with(as(email, Role.OPT)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/opt/report-trimestrali/*"))
                .andReturn().getResponse().getRedirectedUrl();
        return location.substring(location.lastIndexOf('/') + 1);
    }

    private MockHttpServletRequestBuilder countsPost(String path, String email, String id,
                                                     Map<UUID, Integer> counts) throws Exception {
        return countsPost(path, email, id, counts, true);
    }

    private MockHttpServletRequestBuilder countsPost(String path, String email, String id,
                                                     Map<UUID, Integer> counts, boolean confirmed) throws Exception {
        Map<UUID, String> rawCounts = new HashMap<>();
        counts.forEach((measureId, count) -> rawCounts.put(measureId, count == null ? "" : count.toString()));
        return rawCountsPost(path, email, id, rawCounts, confirmed);
    }

    /** POST builder whose line indexes follow the order rendered by the form page, like a browser. */
    private MockHttpServletRequestBuilder rawCountsPost(String path, String email, String id,
                                                        Map<UUID, String> rawCounts, boolean confirmed) throws Exception {
        String html = mvc.perform(get("/opt/report-trimestrali/{id}", id).with(as(email, Role.OPT)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        MockHttpServletRequestBuilder request = post(path.replace("{id}", id)).with(csrf()).with(as(email, Role.OPT));
        if (confirmed) {
            request.param("conferma", "true");
        }
        Matcher matcher = Pattern.compile("name=\"lines\\[(\\d+)\\]\\.measureId\"[^>]*value=\"([^\"]+)\"").matcher(html);
        while (matcher.find()) {
            String index = matcher.group(1);
            UUID measureId = UUID.fromString(matcher.group(2));
            request.param("lines[" + index + "].measureId", measureId.toString());
            request.param("lines[" + index + "].beneficiaries", rawCounts.getOrDefault(measureId, ""));
        }
        return request;
    }

    @Test
    void optCompilesDraftSubmitsAndSeesReceipt() throws Exception {
        String id = createDraft(OPT);

        mvc.perform(countsPost("/opt/report-trimestrali/{id}/salva-bozza", OPT, id,
                        Map.of(psicologico, 12, legale, 0)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/opt/report-trimestrali/" + id));

        mvc.perform(countsPost("/opt/report-trimestrali/{id}/invia", OPT, id,
                        Map.of(psicologico, 12, legale, 0)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/opt/report-trimestrali/" + id + "/ricevuta"));

        mvc.perform(get("/opt/report-trimestrali/{id}/ricevuta", id).with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ricevuta di invio")))
                .andExpect(content().string(containsString("Supporto Psicologico")))
                .andExpect(content().string(containsString(">12<")));

        var saved = reports.findById(UUID.fromString(id)).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(OptReportStatus.INVIATA);
        assertThat(saved.totalBeneficiaries()).isEqualTo(12);

        mvc.perform(get("/opt/report-trimestrali").with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Inviata")))
                // The current quarter is always within its window: updating is still offered.
                .andExpect(content().string(containsString("Visualizza o aggiorna")));
    }

    @Test
    void expiredReportsInListSayOnlyVisualizza() throws Exception {
        UUID optId = recipients.findAllActive().stream()
                .filter(r -> r.getName().equals("OPT Uno Report")).findFirst().orElseThrow().getId();
        OptQuarterlyReport sent = OptQuarterlyReport.draft(optId, new ReportingPeriod(2020, 1),
                List.of(new OptMeasureCount(psicologico, "Supporto Psicologico", 1)),
                Instant.parse("2020-02-01T10:00:00Z"));
        sent.submit(Instant.parse("2020-02-02T10:00:00Z"));
        reports.save(sent);
        reports.save(OptQuarterlyReport.draft(optId, new ReportingPeriod(2020, 2),
                List.of(new OptMeasureCount(psicologico, "Supporto Psicologico", null)),
                Instant.parse("2020-05-01T10:00:00Z")));

        // Both windows are long past: no "aggiorna"/"Riprendi", only viewing remains.
        mvc.perform(get("/opt/report-trimestrali").with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">Visualizza</a>")))
                .andExpect(content().string(not(containsString("Visualizza o aggiorna"))))
                .andExpect(content().string(not(containsString("Riprendi"))));
    }

    @Test
    void submitWithoutConfirmationKeepsDraftAndAsksToConfirm() throws Exception {
        String id = createDraft(OPT);

        mvc.perform(countsPost("/opt/report-trimestrali/{id}/invia", OPT, id,
                        Map.of(psicologico, 12, legale, 0), false))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/opt/report-trimestrali/" + id))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .flash().attribute("errorMessage",
                                "Conferma che i dati sono corretti prima di inviare il report"));

        // The typed counts stay saved in the draft, but nothing was sent yet.
        var saved = reports.findById(UUID.fromString(id)).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(OptReportStatus.BOZZA);
        assertThat(saved.totalBeneficiaries()).isEqualTo(12);

        mvc.perform(get("/opt/report-trimestrali/{id}", id).with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Confermo che i dati sono corretti")));
    }

    @Test
    void submitWithoutSavingDraftFirstSucceeds() throws Exception {
        String id = createDraft(OPT);

        // The confirmation checkbox is usable straight away: no preliminary draft save needed.
        String form = mvc.perform(get("/opt/report-trimestrali/{id}", id).with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(form).contains("id=\"opt-report-confirm\"");
        assertThat(Pattern.compile("id=\"opt-report-confirm\"[^>]*disabled").matcher(form).find()).isFalse();

        mvc.perform(countsPost("/opt/report-trimestrali/{id}/invia", OPT, id,
                        Map.of(psicologico, 4, legale, 1)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/opt/report-trimestrali/" + id + "/ricevuta"));

        assertThat(reports.findById(UUID.fromString(id)).orElseThrow().getStatus())
                .isEqualTo(OptReportStatus.INVIATA);
    }

    @Test
    void tooLargeNumberGetsTheGenericTooLargeMessage() throws Exception {
        String id = createDraft(OPT);

        // The browser already knows the limit: the form carries it and validates before submit.
        mvc.perform(get("/opt/report-trimestrali/{id}", id).with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-max=\"2147483647\"")))
                .andExpect(content().string(containsString("Il numero è troppo grande")));

        mvc.perform(rawCountsPost("/opt/report-trimestrali/{id}/invia", OPT, id,
                        Map.of(psicologico, "99999999999999999999", legale, "0"), true))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Il numero è troppo grande")))
                .andExpect(content().string(not(containsString("massimo consentito"))))
                .andExpect(content().string(not(containsString("Inserisci un numero intero"))));

        assertThat(reports.findById(UUID.fromString(id)).orElseThrow().getStatus())
                .isEqualTo(OptReportStatus.BOZZA);
    }

    @Test
    void scientificNotationGetsTheDigitsOnlyMessage() throws Exception {
        String id = createDraft(OPT);

        mvc.perform(rawCountsPost("/opt/report-trimestrali/{id}/invia", OPT, id,
                        Map.of(psicologico, "1e3", legale, "0"), true))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("notazione scientifica")));

        assertThat(reports.findById(UUID.fromString(id)).orElseThrow().getStatus())
                .isEqualTo(OptReportStatus.BOZZA);
    }

    @Test
    void missingCountShowsFieldErrorAndKeepsDraft() throws Exception {
        String id = createDraft(OPT);
        Map<UUID, Integer> counts = new HashMap<>();
        counts.put(psicologico, 7);

        mvc.perform(countsPost("/opt/report-trimestrali/{id}/invia", OPT, id, counts))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Inserisci il numero di persone assistite per questa misura")));

        var saved = reports.findById(UUID.fromString(id)).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(OptReportStatus.BOZZA);
    }

    @Test
    void negativeCountIsRejectedOnSubmit() throws Exception {
        String id = createDraft(OPT);

        mvc.perform(countsPost("/opt/report-trimestrali/{id}/invia", OPT, id,
                        Map.of(psicologico, -1, legale, 2)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Il numero non può essere negativo")));

        assertThat(reports.findById(UUID.fromString(id)).orElseThrow().getStatus())
                .isEqualTo(OptReportStatus.BOZZA);
    }

    @Test
    void resubmittingASentReportUpdatesTheCurrentCounts() throws Exception {
        String id = createDraft(OPT);
        mvc.perform(countsPost("/opt/report-trimestrali/{id}/invia", OPT, id,
                        Map.of(psicologico, 5, legale, 1)))
                .andExpect(status().is3xxRedirection());
        String receipt = reports.findById(UUID.fromString(id)).orElseThrow().getReceiptNumber();

        // Within the 7-day window the form stays editable even after submission (ADR-034).
        mvc.perform(get("/opt/report-trimestrali/{id}", id).with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("già inviato")))
                .andExpect(content().string(containsString("Invia di nuovo al Banco")));

        mvc.perform(countsPost("/opt/report-trimestrali/{id}/invia", OPT, id,
                        Map.of(psicologico, 99, legale, 99)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/opt/report-trimestrali/" + id + "/ricevuta"));

        // No history: the current row holds the new counts, the first receipt is kept.
        var saved = reports.findById(UUID.fromString(id)).orElseThrow();
        assertThat(saved.getReceiptNumber()).isEqualTo(receipt);
        assertThat(saved.totalBeneficiaries()).isEqualTo(198);
        assertThat(saved.getStatus()).isEqualTo(OptReportStatus.INVIATA);
    }

    @Test
    void measuresAddedLaterAppearInTheReportAndRemovedOnesStay() throws Exception {
        String id = createDraft(OPT);
        UUID nuova = catalogService.addMeasure("Nuova Misura Dinamica", "Categoria Dinamica",
                "Misura dichiarata dopo la creazione della bozza.");

        // The OPT now offers psicologico + nuova, and no longer legale (ADR-034).
        var optRecipient = recipients.findAllActive().stream()
                .filter(r -> r.getName().equals("OPT Uno Report")).findFirst().orElseThrow();
        optRecipient.declareOfferedMeasures(Set.of(psicologico, nuova));
        recipients.save(optRecipient);

        // The new measure shows up in the form; the removed one stays (closed with 0).
        mvc.perform(get("/opt/report-trimestrali/{id}", id).with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nuova Misura Dinamica")))
                .andExpect(content().string(containsString("Tutela legale")));

        mvc.perform(countsPost("/opt/report-trimestrali/{id}/invia", OPT, id,
                        Map.of(psicologico, 3, legale, 0, nuova, 4)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/opt/report-trimestrali/" + id + "/ricevuta"));

        var saved = reports.findById(UUID.fromString(id)).orElseThrow();
        assertThat(saved.getLines()).extracting(it.unina.picus.reporting.domain.OptMeasureCount::measureId)
                .containsExactlyInAnyOrder(psicologico, legale, nuova);
        assertThat(saved.totalBeneficiaries()).isEqualTo(7);
    }

    /** POST /invia with totals and the optional age subdivision, following the rendered form. */
    private MockHttpServletRequestBuilder submitWithAges(String email, String id,
                                                         Map<UUID, Integer> totals,
                                                         Map<UUID, OptAgeCounts> ages) throws Exception {
        String html = mvc.perform(get("/opt/report-trimestrali/{id}", id).with(as(email, Role.OPT)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        MockHttpServletRequestBuilder request = post("/opt/report-trimestrali/{id}/invia".replace("{id}", id))
                .with(csrf()).with(as(email, Role.OPT)).param("conferma", "true");
        Matcher matcher = Pattern.compile("name=\"lines\\[(\\d+)\\]\\.measureId\"[^>]*value=\"([^\"]+)\"").matcher(html);
        while (matcher.find()) {
            String index = matcher.group(1);
            UUID measureId = UUID.fromString(matcher.group(2));
            request.param("lines[" + index + "].measureId", measureId.toString());
            Integer total = totals.get(measureId);
            request.param("lines[" + index + "].beneficiaries", total == null ? "" : total.toString());
            OptAgeCounts a = ages.getOrDefault(measureId, OptAgeCounts.EMPTY);
            request.param("lines[" + index + "].under18", a.under18() == null ? "" : a.under18().toString());
            request.param("lines[" + index + "].from18to29", a.from18to29() == null ? "" : a.from18to29().toString());
            request.param("lines[" + index + "].from30to64", a.from30to64() == null ? "" : a.from30to64().toString());
            request.param("lines[" + index + "].over64", a.over64() == null ? "" : a.over64().toString());
        }
        return request;
    }

    @Test
    void completeAgeSubdivisionSubmitsAndIsVisibleOnReceiptAndBancoDetail() throws Exception {
        String id = createDraft(OPT);

        // The optional subdivision starts collapsed in the form.
        mvc.perform(get("/opt/report-trimestrali/{id}", id).with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<details class=\"rep-age-group\"")))
                .andExpect(content().string(containsString("Suddivisione per età (facoltativa)")));

        mvc.perform(submitWithAges(OPT, id,
                        Map.of(psicologico, 10, legale, 0),
                        Map.of(psicologico, new OptAgeCounts(1, 2, 3, 4))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/opt/report-trimestrali/" + id + "/ricevuta"));

        mvc.perform(get("/opt/report-trimestrali/{id}/ricevuta", id).with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Supporto Psicologico (0-18)")))
                .andExpect(content().string(containsString("Supporto Psicologico (18-29)")))
                .andExpect(content().string(containsString("Supporto Psicologico (65+)")))
                .andExpect(content().string(containsString(">1<")))
                .andExpect(content().string(containsString(">4<")));

        mvc.perform(get("/banco/report-trimestrali/{id}", id).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Supporto Psicologico (30-64)")))
                .andExpect(content().string(containsString(">3<")));

        var saved = reports.findById(UUID.fromString(id)).orElseThrow();
        assertThat(saved.getLines().stream()
                .filter(l -> l.measureId().equals(psicologico)).findFirst().orElseThrow().ages())
                .isEqualTo(new OptAgeCounts(1, 2, 3, 4));
    }

    @Test
    void partialOrNonMatchingAgeSubdivisionBlocksSubmit() throws Exception {
        String id = createDraft(OPT);

        mvc.perform(submitWithAges(OPT, id,
                        Map.of(psicologico, 10, legale, 0),
                        Map.of(psicologico, new OptAgeCounts(1, null, null, null))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lascia vuota tutta la suddivisione")))
                // Re-rendered with the typed band: the section reopens so the error is visible.
                .andExpect(content().string(containsString("open=\"open\"")));

        mvc.perform(submitWithAges(OPT, id,
                        Map.of(psicologico, 10, legale, 0),
                        Map.of(psicologico, new OptAgeCounts(1, 2, 3, 3))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("deve coincidere con il totale")));

        assertThat(reports.findById(UUID.fromString(id)).orElseThrow().getStatus())
                .isEqualTo(OptReportStatus.BOZZA);
    }

    @Test
    void measuresRemovedBeforeAnyDraftStillBelongToTheQuarter() throws Exception {
        // The OPT offered both measures during the quarter, then removed them all
        // before ever opening the report: the quarter's report must still list them.
        var optRecipient = recipients.findAllActive().stream()
                .filter(r -> r.getName().equals("OPT Uno Report")).findFirst().orElseThrow();
        optRecipient.declareOfferedMeasures(Set.of());
        recipients.save(optRecipient);

        String id = createDraft(OPT);
        mvc.perform(get("/opt/report-trimestrali/{id}", id).with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Supporto Psicologico")))
                .andExpect(content().string(containsString("Tutela legale")));

        mvc.perform(countsPost("/opt/report-trimestrali/{id}/invia", OPT, id,
                        Map.of(psicologico, 3, legale, 0)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/opt/report-trimestrali/" + id + "/ricevuta"));

        var saved = reports.findById(UUID.fromString(id)).orElseThrow();
        assertThat(saved.totalBeneficiaries()).isEqualTo(3);
        assertThat(saved.getStatus()).isEqualTo(OptReportStatus.INVIATA);
    }

    @Test
    void closedPeriodAndOptWithoutMeasuresCannotStartAReport() throws Exception {
        mvc.perform(post("/opt/report-trimestrali/nuova").param("periodo", "2020-Q1")
                        .with(csrf()).with(as(OPT, Role.OPT)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/opt/report-trimestrali"));

        mvc.perform(post("/opt/report-trimestrali/nuova").param("periodo", currentPeriod)
                        .with(csrf()).with(as(NO_MEASURES_OPT, Role.OPT)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/opt/report-trimestrali"));

        mvc.perform(get("/opt/report-trimestrali").with(as(NO_MEASURES_OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Da compilare"))));
    }

    @Test
    void onlyTheOwningOptCanAccessAReport() throws Exception {
        String id = createDraft(OPT);

        mvc.perform(get("/opt/report-trimestrali/{id}", id).with(as(OTHER_OPT, Role.OPT)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/opt/report-trimestrali/{id}", "non-un-uuid").with(as(OPT, Role.OPT)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/opt/report-trimestrali").with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/opt/report-trimestrali").with(as(BANCO, Role.BANCO)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/report-trimestrali").with(as(OPT, Role.OPT)))
                .andExpect(status().isNotFound());
    }

    @Test
    void optDashboardShowsTheReportCard() throws Exception {
        mvc.perform(get("/opt/dashboard").with(as(OPT, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/opt/report-trimestrali\"")))
                .andExpect(content().string(containsString("Report trimestrali")));
    }
}
