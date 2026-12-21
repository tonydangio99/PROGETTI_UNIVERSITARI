package it.unina.picus.reporting;

import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.reporting.domain.BeneficiaryCounts;
import it.unina.picus.reporting.domain.ContractType;
import it.unina.picus.reporting.domain.Effort;
import it.unina.picus.reporting.domain.Employment;
import it.unina.picus.reporting.domain.OperatorLevel;
import it.unina.picus.reporting.domain.OperatorType;
import it.unina.picus.reporting.domain.PersonalData;
import it.unina.picus.reporting.domain.QuarterlyReport;
import it.unina.picus.reporting.domain.QuarterlyReportRepository;
import it.unina.picus.reporting.domain.ReportStatus;
import it.unina.picus.reporting.domain.ReportingPeriod;
import it.unina.picus.reporting.domain.ServiceNetwork;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US#91 (Consultazione schede trimestrali filtrate per erogatore) e
 * US#116 (Approvazione scheda trimestrale da parte del Banco), secondo ADR-028.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BancoReportingIntegrationTest {

    private static final String BANCO = "banco.review@picus.it";
    private static final String OP_ROSSI = "rossi.review@picus.it";
    private static final String OP_BIANCHI = "bianchi.review@picus.it";
    private static final String OPT = "opt.review@picus.it";

    @Autowired MockMvc mvc;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;
    @Autowired QuarterlyReportRepository reports;

    private UUID rossiId;
    private UUID bianchiId;

    @BeforeEach
    void setUp() {
        identityService.registerUser(BANCO, "password", Role.BANCO);
        rossiId = register(OP_ROSSI, "Mario Rossi", Role.OPERATORE, RecipientType.OPERATORE);
        bianchiId = register(OP_BIANCHI, "Laura Bianchi", Role.OPERATORE, RecipientType.OPERATORE);
        register(OPT, "OPT Caserta", Role.OPT, RecipientType.OPT);
    }

    private UUID register(String email, String name, Role role, RecipientType type) {
        UUID id = identityService.registerUser(email, "password", role);
        recipients.save(new Recipient(id, name, type, "Napoli (NA)", email, null, Set.of(), true));
        return id;
    }

    private static RequestPostProcessor as(String email, Role role) {
        return user(email).roles(role.name());
    }

    private QuarterlyReport buildSubmitted(UUID operatorId, String fiscalCode, int year, int quarter) {
        Instant t = Instant.parse(year + "-03-10T10:00:00Z");
        QuarterlyReport r = QuarterlyReport.draft(operatorId, new ReportingPeriod(year, quarter), t);
        r.updatePersonalData(new PersonalData("Nome", "Cognome", "Napoli", LocalDate.of(1980, 1, 1), fiscalCode), t);
        r.updateEmployment(new Employment(OperatorType.ASSISTENTE_SOCIALE, ContractType.FULL_TIME_INDETERMINATO, OperatorLevel.D1), t);
        r.updateEffort(new Effort(new BigDecimal("19.50"), 80), t);
        r.updateBeneficiaries(new BeneficiaryCounts(4, 12, 7, 5, 3, 4, 3, 2, 1, 0, 0, 0), t);
        r.updateServiceNetwork(new ServiceNetwork(2, 1), t);
        r.submit(t.plusSeconds(60));
        return r;
    }

    @Test
    void nonBancoUsersGet404OnBancoReportingRoutes() throws Exception {
        QuarterlyReport r = buildSubmitted(rossiId, "RSSMRA80A01F839W", 2026, 4);
        reports.save(r);

        mvc.perform(get("/banco/rendicontazione").with(as(OP_ROSSI, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/rendicontazione").with(as(OPT, Role.OPT)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/banco/rendicontazione/schede/{id}/approva", r.getId())
                        .with(csrf()).with(as(OP_ROSSI, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/banco/rendicontazione/schede/{id}/approva", r.getId())
                        .with(csrf()).with(as(OPT, Role.OPT)))
                .andExpect(status().isNotFound());
    }

    @Test
    void bancoDashboardBadgesReceivedQuarterlyReportsAwaitingReview() throws Exception {
        reports.save(buildSubmitted(rossiId, "RSSMRA80A01F839W", 2026, 4));
        reports.save(buildSubmitted(bianchiId, "RSSMRA80A01F839W", 2026, 4));

        // Neither an already approved report nor a draft counts as "in attesa".
        QuarterlyReport approved = buildSubmitted(rossiId, "RSSMRA80A01F839W", 2026, 3);
        approved.approve(Instant.parse("2026-03-10T11:00:00Z"));
        reports.save(approved);
        reports.save(QuarterlyReport.draft(bianchiId, new ReportingPeriod(2026, 3), Instant.now()));

        mvc.perform(get("/banco").with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("pendingBancoReportsCount", 2L))
                .andExpect(content().string(containsString("2 in attesa")))
                .andExpect(content().string(containsString(">Schede Trimestrali</a>")))
                .andExpect(content().string(not(containsString(">Rendicontazione</a>"))));
    }

    @Test
    void bancoListExcludesDraftsAndEncryptedFieldsAndFiltersByPeriodAndOperator() throws Exception {
        QuarterlyReport draftBianchi = QuarterlyReport.draft(bianchiId, new ReportingPeriod(2026, 3), Instant.now());
        reports.save(draftBianchi);

        QuarterlyReport rossiQ4 = buildSubmitted(rossiId, "RSSMRA80A01F839W", 2026, 4);
        reports.save(rossiQ4);

        QuarterlyReport bianchiQ4 = buildSubmitted(bianchiId, "RSSMRA80A01F839W", 2026, 4);
        reports.save(bianchiQ4);

        // Elenco completo: mostra entrambe le inviate ma non la bozza né il codice fiscale cifrato (ADR-028)
        mvc.perform(get("/banco/rendicontazione").with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mario Rossi")))
                .andExpect(content().string(containsString("Laura Bianchi")))
                .andExpect(content().string(not(containsString(draftBianchi.getId().toString()))))
                .andExpect(content().string(not(containsString("RSSMRA80A01F839W"))));

        // Filtro per trimestre e operatore: la riga della lista filtrata è solo quella di
        // Rossi (il link alla scheda di Bianchi resta presente solo nel menu notifiche
        // globale della campanellina, che non è filtrato).
        mvc.perform(get("/banco/rendicontazione")
                        .param("periodo", "2026-Q4")
                        .param("operatorId", rossiId.toString())
                        .with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(rossiQ4.getId().toString())))
                .andExpect(content().string(not(containsString(
                        "/banco/rendicontazione/schede/" + bianchiQ4.getId() + "\">Apri scheda"))));

        // Nessuna scheda per il filtro selezionato
        mvc.perform(get("/banco/rendicontazione")
                        .param("periodo", "2024-Q1")
                        .with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nessuna scheda inviata per i filtri selezionati")));

        // Bozza non visibile neanche per dettaglio diretto
        mvc.perform(get("/banco/rendicontazione/schede/{id}", draftBianchi.getId()).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isNotFound());
    }

    @Test
    void bancoViewsDecryptedDetailAndApprovesSubmittedReport() throws Exception {
        QuarterlyReport r = buildSubmitted(rossiId, "RSSMRA80A01F839W", 2026, 4);
        reports.save(r);

        // Dettaglio mostra codice fiscale decifrato e pulsante Approva; la conferma
        // usa la modale custom del sito (data-confirm-*), non il confirm() del browser.
        mvc.perform(get("/banco/rendicontazione/schede/{id}", r.getId()).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("RSSMRA80A01F839W")))
                .andExpect(content().string(containsString("data-confirm-title=\"Confermare l'approvazione definitiva della scheda trimestrale?\"")))
                .andExpect(content().string(not(containsString("return confirm("))))
                .andExpect(content().string(containsString("Approva")));

        // Approvazione
        mvc.perform(post("/banco/rendicontazione/schede/{id}/approva", r.getId())
                        .with(csrf()).with(as(BANCO, Role.BANCO)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/rendicontazione/schede/" + r.getId()))
                .andExpect(flash().attributeExists("successMessage"));

        QuarterlyReport updated = reports.findById(r.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(ReportStatus.APPROVATA);
        assertThat(updated.getApprovedAt()).isNotNull();

        // Dopo l'approvazione il pulsante Approva non è più disponibile; il formato
        // di export si sceglie con i radio del segmented control, non con un select.
        mvc.perform(get("/banco/rendicontazione/schede/{id}", r.getId()).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Approvata")))
                .andExpect(content().string(containsString("name=\"formato\"")))
                .andExpect(content().string(containsString("value=\"XLSX\"")))
                .andExpect(content().string(not(containsString("id=\"detail-export-formato\""))))
                .andExpect(content().string(not(containsString("/approva"))));

        // Un tentativo diretto di rifiuto o seconda approvazione su scheda già APPROVATA viene respinto
        mvc.perform(post("/banco/rendicontazione/schede/{id}/rifiuta", r.getId())
                        .param("reason", "Motivo tardivo")
                        .with(csrf()).with(as(BANCO, Role.BANCO)))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(reports.findById(r.getId()).orElseThrow().getStatus()).isEqualTo(ReportStatus.APPROVATA);

        // L'Operatore proprietario vede lo stato Approvata in /schede
        mvc.perform(get("/schede").with(as(OP_ROSSI, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Approvata")));
    }

    // US#117 AC1 lato Banco: un ESTERNO_OPT (pagato dalla OPT, senza IBAN, non tenuto a
    // rendicontare al Banco) non compare né nella tendina degli erogatori né nello storico,
    // anche se per qualche via avesse una scheda inviata.
    @Test
    void bancoHistoryExcludesEsternoOptOperatorFromFilterAndList() throws Exception {
        String email = "conti.review@picus.it";
        UUID esternoOptId = identityService.registerUser(email, "password", Role.OPERATORE);
        recipients.save(new Recipient(esternoOptId, "Elena Conti", RecipientType.OPERATORE,
                OperatorCategory.ESTERNO_OPT, "Elena", "Conti", "F", "Avellino (AV)",
                LocalDate.of(1991, 4, 12), "CNTLNE91D52A509K", null,
                "Avellino (AV)", "064008", email, "0825-5551212",
                Set.of(), Set.of(), false, false, true, null));
        QuarterlyReport esternoReport = buildSubmitted(esternoOptId, "CNTLNE91D52A509K", 2026, 4);
        reports.save(esternoReport);
        reports.save(buildSubmitted(rossiId, "RSSMRA80A01F839W", 2026, 4));

        // Elenco completo: Elena non compare (né come riga né nella tendina), Mario sì.
        mvc.perform(get("/banco/rendicontazione").with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mario Rossi")))
                .andExpect(content().string(not(containsString("Elena Conti"))))
                .andExpect(content().string(not(containsString(esternoReport.getId().toString()))));

        // Filtro esplicito per l'operatore ESTERNO_OPT: nessuna scheda nello storico Banco.
        mvc.perform(get("/banco/rendicontazione")
                        .param("operatorId", esternoOptId.toString())
                        .with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nessuna scheda inviata per i filtri selezionati")));
    }
}
