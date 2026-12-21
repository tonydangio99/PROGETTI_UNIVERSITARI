package it.unina.picus.reporting;

import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.reporting.domain.BeneficiaryCounts;
import it.unina.picus.reporting.domain.Effort;
import it.unina.picus.reporting.domain.Employment;
import it.unina.picus.reporting.domain.OperatorLevel;
import it.unina.picus.reporting.domain.OperatorType;
import it.unina.picus.reporting.domain.ContractType;
import it.unina.picus.reporting.domain.PersonalData;
import it.unina.picus.reporting.domain.QuarterlyReport;
import it.unina.picus.reporting.domain.QuarterlyReportRepository;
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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US#117 (Consultazione storico e stato) e US#118 (Filtro storico schede trimestrali).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OperatoreReportHistoryIntegrationTest {

    private static final String OP_A = "history.a@picus.it";
    private static final String OP_B = "history.b@picus.it";
    private static final String OPT = "history.opt@picus.it";

    @Autowired MockMvc mvc;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;
    @Autowired QuarterlyReportRepository reports;

    private UUID opAId;
    private UUID opBId;

    @BeforeEach
    void setUp() {
        opAId = register(OP_A, Role.OPERATORE, RecipientType.OPERATORE);
        opBId = register(OP_B, Role.OPERATORE, RecipientType.OPERATORE);
        register(OPT, Role.OPT, RecipientType.OPT);
    }

    private UUID register(String email, Role role, RecipientType type) {
        UUID id = identityService.registerUser(email, "password", role);
        recipients.save(new Recipient(id, email, type, "Napoli (NA)", email, null, Set.of(), true));
        return id;
    }

    private static RequestPostProcessor as(String email, Role role) {
        return user(email).roles(role.name());
    }

    private QuarterlyReport buildSubmitted(UUID operatorId, int year, int quarter) {
        Instant t = Instant.parse(year + "-03-10T10:00:00Z");
        QuarterlyReport r = QuarterlyReport.draft(operatorId, new ReportingPeriod(year, quarter), t);
        r.updatePersonalData(new PersonalData("Mario", "Rossi", "Napoli", LocalDate.of(1980, 1, 1), "RSSMRA80A01F839W"), t);
        r.updateEmployment(new Employment(OperatorType.PSICOLOGO, ContractType.CO_CO_CO, OperatorLevel.D2), t);
        r.updateEffort(new Effort(new BigDecimal("20.00"), 100), t);
        r.updateBeneficiaries(new BeneficiaryCounts(5, 10, 6, 4, 2, 3, 3, 2, 1, 0, 0, 0), t);
        r.updateServiceNetwork(new ServiceNetwork(2, 1), t);
        r.submit(t.plusSeconds(60));
        return r;
    }

    @Test
    void emptyHistoryShowsInformativeMessageAndStartOption() throws Exception {
        mvc.perform(get("/schede").with(as(OP_A, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nessuna scheda trimestrale presente")));
    }

    @Test
    void historyShowsAllStatusesAndReadOnlyDetailForSubmittedAndApproved() throws Exception {
        QuarterlyReport draft = QuarterlyReport.draft(opAId, new ReportingPeriod(2025, 1), Instant.parse("2025-02-01T10:00:00Z"));
        reports.save(draft);

        QuarterlyReport submitted = buildSubmitted(opAId, 2025, 2);
        reports.save(submitted);

        QuarterlyReport approved = buildSubmitted(opAId, 2026, 4);
        approved.approve(Instant.parse("2026-12-05T12:00:00Z"));
        reports.save(approved);

        mvc.perform(get("/schede").with(as(OP_A, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2025 – T1")))
                .andExpect(content().string(containsString("2025 – T2")))
                .andExpect(content().string(containsString("2026 – T4")))
                .andExpect(content().string(containsString("Bozza")))
                .andExpect(content().string(containsString("In attesa di valutazione")))
                .andExpect(content().string(containsString("Approvata")));

        // Scheda approvata accessibile in sola lettura senza pulsanti di modifica
        mvc.perform(get("/schede/{id}/ricevuta", approved.getId()).with(as(OP_A, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Approvata")))
                .andExpect(content().string(not(containsString("Salva e continua"))));

        // Tentativo di modifica su scheda approvata reindirizza alla ricevuta
        mvc.perform(get("/schede/{id}/sezioni/1", approved.getId()).with(as(OP_A, Role.OPERATORE)))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void filtersByYearQuarterAndStatusWorkIndividuallyAndCombined() throws Exception {
        reports.save(buildSubmitted(opAId, 2025, 2));
        QuarterlyReport approved2026Q4 = buildSubmitted(opAId, 2026, 4);
        approved2026Q4.approve(Instant.parse("2026-12-06T09:00:00Z"));
        reports.save(approved2026Q4);

        // Filtro per anno + trimestre
        mvc.perform(get("/schede")
                        .param("anno", "2026")
                        .param("trimestre", "T4")
                        .with(as(OP_A, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2026 – T4")))
                .andExpect(content().string(not(containsString("2025 – T2"))));

        // Filtro per stato APPROVATA
        mvc.perform(get("/schede")
                        .param("stato", "APPROVATA")
                        .with(as(OP_A, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2026 – T4")))
                .andExpect(content().string(not(containsString("2025 – T2"))));

        // Nessun risultato per anno 2022
        mvc.perform(get("/schede")
                        .param("anno", "2022")
                        .with(as(OP_A, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nessuna scheda trovata per i filtri selezionati")))
                .andExpect(content().string(containsString("Azzera filtri")));

        // AC3: i filtri seguono l'Operatore nel dettaglio e "Torna alle schede" li ripristina
        String receiptUrl = "/schede/" + approved2026Q4.getId() + "/ricevuta";
        mvc.perform(get("/schede")
                        .param("anno", "2026")
                        .param("trimestre", "T4")
                        .with(as(OP_A, Role.OPERATORE)))
                .andExpect(content().string(containsString(receiptUrl + "?anno=2026&amp;trimestre=T4")));
        mvc.perform(get(receiptUrl)
                        .param("anno", "2026")
                        .param("trimestre", "T4")
                        .with(as(OP_A, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/schede?anno=2026&amp;trimestre=T4\"")));
        mvc.perform(get(receiptUrl).with(as(OP_A, Role.OPERATORE)))
                .andExpect(content().string(containsString("href=\"/schede\"")));

        // Anno non valido nell'URL: ignorato come trimestre e stato non validi, nessuna pagina di errore
        mvc.perform(get("/schede")
                        .param("anno", "abc")
                        .with(as(OP_A, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2026 – T4")))
                .andExpect(content().string(containsString("2025 – T2")));
    }

    @Test
    void isolationHidesOtherOperatorReportsAndBlocksOpt() throws Exception {
        QuarterlyReport ofB = buildSubmitted(opBId, 2026, 4);
        reports.save(ofB);

        mvc.perform(get("/schede").with(as(OP_A, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("2026 – T4"))));

        mvc.perform(get("/schede/{id}/ricevuta", ofB.getId()).with(as(OP_A, Role.OPERATORE)))
                .andExpect(status().isNotFound());

        mvc.perform(get("/schede").with(as(OPT, Role.OPT)))
                .andExpect(status().isNotFound());
    }
}
