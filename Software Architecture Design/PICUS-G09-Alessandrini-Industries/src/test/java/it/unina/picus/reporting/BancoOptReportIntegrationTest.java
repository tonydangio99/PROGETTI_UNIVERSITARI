package it.unina.picus.reporting;

import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.reporting.domain.OptMeasureCount;
import it.unina.picus.reporting.domain.OptQuarterlyReport;
import it.unina.picus.reporting.domain.OptQuarterlyReportRepository;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US#146 end to end (ADR-034): the Banco lists only submitted OPT reports, filters by
 * quarter and OPT, sees per-measure totals and how many OPT are still missing.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BancoOptReportIntegrationTest {

    private static final String BANCO = "banco.opt.view@picus.it";
    private static final String OPERATORE = "operatore.opt.view@picus.it";
    private static final String OPT1 = "opt1.view@picus.it";
    private static final String OPT2 = "opt2.view@picus.it";
    private static final String OPT3 = "opt3.view@picus.it";
    private static final String OPT1_NAME = "OPT Uno Vista";
    private static final String OPT2_NAME = "OPT Due Vista";

    @Autowired MockMvc mvc;
    @Autowired CatalogService catalogService;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;
    @Autowired OptQuarterlyReportRepository reports;

    private final ReportingPeriod current =
            ReportingPeriod.containing(LocalDate.now(ZoneId.of("Europe/Rome")));

    private UUID psicologico;
    private UUID legale;
    private UUID opt1Id;
    private UUID opt2Id;
    private UUID opt3Id;
    private UUID report1Id;

    @BeforeEach
    void setUp() {
        psicologico = catalogService.addMeasure("Supporto Psicologico", "Salute e Benessere", "Colloqui di supporto.");
        legale = catalogService.addMeasure("Tutela legale", "Tutela Diritti e Finanza", "Consulenza legale.");
        identityService.registerUser(BANCO, "password", Role.BANCO);
        opt1Id = registerOpt(OPT1, OPT1_NAME, Set.of(psicologico, legale));
        opt2Id = registerOpt(OPT2, OPT2_NAME, Set.of(psicologico));
        opt3Id = registerOpt(OPT3, "OPT Tre Vista", Set.of(psicologico));
        UUID operatoreId = identityService.registerUser(OPERATORE, "password", Role.OPERATORE);
        recipients.save(new Recipient(operatoreId, OPERATORE, RecipientType.OPERATORE,
                "Napoli (NA)", OPERATORE, null, Set.of(), true));

        report1Id = seedSubmitted(opt1Id, current, Map.of(psicologico, 10, legale, 4));
        seedSubmitted(opt2Id, current, Map.of(psicologico, 3));
        // Another quarter: must not leak into the current-quarter totals.
        seedSubmitted(opt1Id, current.previous(), Map.of(psicologico, 99));
    }

    private UUID registerOpt(String email, String name, Set<UUID> measures) {
        UUID id = identityService.registerUser(email, "password", Role.OPT);
        recipients.save(new Recipient(id, name, RecipientType.OPT, "Napoli (NA)", email, null, measures, Set.of(), true));
        return id;
    }

    private UUID seedSubmitted(UUID optId, ReportingPeriod period, Map<UUID, Integer> counts) {
        Map<UUID, String> names = Map.of(psicologico, "Supporto Psicologico", legale, "Tutela legale");
        List<OptMeasureCount> lines = counts.entrySet().stream()
                .map(e -> new OptMeasureCount(e.getKey(), names.get(e.getKey()), null))
                .toList();
        OptQuarterlyReport report = OptQuarterlyReport.draft(optId, period, lines, Instant.now());
        report.updateCounts(counts, Instant.now());
        report.submit(Instant.now());
        return reports.save(report).getId();
    }

    private static RequestPostProcessor as(String email, Role role) {
        return user(email).roles(role.name());
    }

    @Test
    void bancoSeesReportsTotalsAloneQuarterAndCompleteness() throws Exception {
        int totalActiveOpts = (int) recipients.findAllActive().stream()
                .filter(r -> r.getType() == RecipientType.OPT).count();

        mvc.perform(get("/banco/report-trimestrali").param("periodo", current.code())
                        .with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(OPT1_NAME)))
                .andExpect(content().string(containsString(OPT2_NAME)))
                // per-measure totals of the quarter: 10 + 3 and 4, not the previous quarter's 99
                .andExpect(content().string(containsString("<strong>13</strong>")))
                .andExpect(content().string(containsString("<strong>4</strong>")))
                .andExpect(content().string(not(containsString("<strong>99</strong>"))))
                .andExpect(content().string(containsString("2 su " + totalActiveOpts)))
                .andExpect(content().string(containsString("non hanno ancora inviato")));
    }

    @Test
    void bancoCanFilterBySingleOpt() throws Exception {
        var result = mvc.perform(get("/banco/report-trimestrali")
                        .param("periodo", current.code())
                        .param("optId", opt1Id.toString())
                        .with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<strong>10</strong>")))
                .andReturn();
        // The OPT2 name still appears in the filter dropdown options, so check the model rows.
        var view = (it.unina.picus.reporting.application.BancoOptReportsView)
                result.getModelAndView().getModel().get("result");
        assertThat(view.reports()).extracting(it.unina.picus.reporting.application.BancoOptReportSummaryView::optId)
                .containsExactly(opt1Id);
    }

    @Test
    void bancoSeesEmptyMessageWhenNoReportMatchesTheFilters() throws Exception {
        mvc.perform(get("/banco/report-trimestrali").param("periodo", "2030-Q1")
                        .with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nessun report OPT per i filtri selezionati")));
    }

    @Test
    void bancoOpensTheDetailOfASubmittedReport() throws Exception {
        mvc.perform(get("/banco/report-trimestrali/{id}", report1Id).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(OPT1_NAME)))
                .andExpect(content().string(containsString("Supporto Psicologico")))
                .andExpect(content().string(containsString("Tutela legale")))
                .andExpect(content().string(containsString(">10<")))
                .andExpect(content().string(containsString(">4<")));
    }

    @Test
    void bancoDoesNotSeeDrafts() throws Exception {
        OptQuarterlyReport draft = OptQuarterlyReport.draft(opt3Id, current,
                List.of(new OptMeasureCount(psicologico, "Supporto Psicologico", null)), Instant.now());
        UUID draftId = reports.save(draft).getId();

        mvc.perform(get("/banco/report-trimestrali/{id}", draftId).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isNotFound());
    }

    @Test
    void onlyBancoCanAccessTheView() throws Exception {
        mvc.perform(get("/banco/report-trimestrali").with(as(OPT1, Role.OPT)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/report-trimestrali").with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/report-trimestrali/{id}", report1Id).with(as(OPT1, Role.OPT)))
                .andExpect(status().isNotFound());
    }

    @Test
    void bancoSeesWhichOptsAreMissingByName() throws Exception {
        var result = mvc.perform(get("/banco/report-trimestrali").param("periodo", current.code())
                        .with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT che non hanno ancora inviato il report trimestrale")))
                .andExpect(content().string(containsString("OPT Tre Vista")))
                .andReturn();
        var view = (it.unina.picus.reporting.application.BancoOptReportsView)
                result.getModelAndView().getModel().get("result");
        // Other test classes may leave extra active OPTs behind, so assert membership, not exactness.
        assertThat(view.missingOpts()).extracting(it.unina.picus.reporting.application.OptOptionView::name)
                .contains("OPT Tre Vista")
                .doesNotContain(OPT1_NAME, OPT2_NAME);
        assertThat(view.notSentOptCount()).isEqualTo(view.missingOpts().size());
    }

    @Test
    void bancoPrintsDirectlyFromTheReportAndListPages() throws Exception {
        // Like the OPT receipt: the page itself carries a "Stampa" button calling
        // window.print() (the browser preview opens from here; Save as PDF there).
        // No intermediate print page and no /stampa route exist.
        mvc.perform(get("/banco/report-trimestrali/{id}", report1Id).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("window.print()")))
                .andExpect(content().string(containsString(">Stampa</button>")))
                .andExpect(content().string(not(containsString("Stampa / salva come PDF"))))
                .andExpect(content().string(containsString("Supporto Psicologico")))
                .andExpect(content().string(containsString(">10<")));

        mvc.perform(get("/banco/report-trimestrali").param("periodo", current.code())
                        .with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("window.print()")));

        mvc.perform(get("/banco/report-trimestrali/stampa").with(as(BANCO, Role.BANCO)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/report-trimestrali/{id}/stampa", report1Id).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isNotFound());
    }

    @Test
    void bancoSeesNoPrintButtonWhenTheFilteredOptHasNotSentAnyReport() throws Exception {
        // Filtering on OPT3 (no report sent for the quarter): there is nothing to print.
        mvc.perform(get("/banco/report-trimestrali")
                        .param("periodo", current.code())
                        .param("optId", opt3Id.toString())
                        .with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("window.print()"))));
    }

    @Test
    void bancoDashboardShowsTheOptReportsCard() throws Exception {
        mvc.perform(get("/banco/dashboard").with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/banco/report-trimestrali\"")))
                .andExpect(content().string(containsString("Report trimestrali OPT")));
    }
}
