package it.unina.picus.reporting;

import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US#98 end-to-end tests: rejection by Banco with mandatory reason and resubmission by Operatore,
 * preserving ADR-025, ADR-027 and ADR-028.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BancoReportRejectionIntegrationTest {

    private static final String OPERATORE = "rossi.reject@picus.it";
    private static final String OPT = "opt.reject@picus.it";
    private static final String BANCO = "banco.reject@picus.it";

    @Autowired MockMvc mvc;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;

    // Fixed clock at 10/01/2027 (see FixedClockConfig): inside the submission window of Q4 2026.
    private final String currentPeriod = "2026-Q4";

    @BeforeEach
    void setUp() {
        identityService.registerUser(BANCO, "password", Role.BANCO);
        UUID opId = identityService.registerUser(OPERATORE, "password", Role.OPERATORE);
        // INTERNO_BANCO: a Banco-funded operator, so the Schede card renders (US#117 AC1).
        recipients.save(new Recipient(opId, "Dr. Mario Rossi", RecipientType.OPERATORE,
                it.unina.picus.organizations.api.OperatorCategory.INTERNO_BANCO,
                null, null, null, null, null, null, null,
                "Napoli (NA)", null, null, OPERATORE, null, Set.of(), Set.of(), false, false, true, null));
        UUID optId = identityService.registerUser(OPT, "password", Role.OPT);
        recipients.save(new Recipient(optId, "OPT Centro", RecipientType.OPT,
                "Napoli (NA)", OPT, null, Set.of(), true));
    }

    private static RequestPostProcessor as(String email, Role role) {
        return user(email).roles(role.name());
    }

    private MockHttpServletRequestBuilder section(String id, int n) {
        return post("/schede/{id}/sezioni/{n}", id, n).with(csrf()).with(as(OPERATORE, Role.OPERATORE));
    }

    private String createAndSubmitReport() throws Exception {
        String redirect = mvc.perform(post("/schede/nuova").param("periodo", currentPeriod)
                        .with(csrf()).with(as(OPERATORE, Role.OPERATORE)))
                .andReturn().getResponse().getRedirectedUrl();
        String id = redirect.split("/")[2];

        mvc.perform(section(id, 1).param("firstName", "Mario").param("lastName", "Rossi")
                .param("birthPlace", "Napoli").param("birthDate", "1980-01-01")
                .param("fiscalCode", "RSSMRA80A01F839W"));
        mvc.perform(section(id, 2).param("operatorType", "PSICOLOGO").param("contractType", "CO_CO_CO")
                .param("level", "D2"));
        mvc.perform(section(id, 3).param("hourlyCost", "18.50").param("hours", "120"));
        mvc.perform(section(id, 4).param("households", "8").param("beneficiaries", "20")
                .param("women", "12").param("men", "8")
                .param("under18", "5").param("from18to29", "5").param("from30to64", "6").param("over64", "4")
                .param("withDisabilities", "2").param("thirdCountryNationals", "3")
                .param("foreignersAndMinorities", "3").param("homeless", "1"));
        mvc.perform(section(id, 5).param("householdsToPublicServices", "4").param("householdsToPrivateServices", "2"));

        mvc.perform(post("/schede/{id}/invia", id).param("conferma", "true")
                        .with(csrf()).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(redirectedUrl("/schede/" + id + "/ricevuta"));
        return id;
    }

    // US#98 BDD scenarios: Banco rejects with reason -> Operatore sees reason, edits prefilled data and resubmits.
    @Test
    void bancoRejectsReportAndOperatoreFixesAndResubmits() throws Exception {
        String id = createAndSubmitReport();

        // List does NOT expose encrypted personal data or hourly cost (ADR-027, ADR-028).
        mvc.perform(get("/banco/rendicontazione").with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Dr. Mario Rossi")))
                .andExpect(content().string(containsString("In attesa di valutazione")))
                .andExpect(content().string(not(containsString("RSSMRA80A01F839W"))))
                .andExpect(content().string(not(containsString("18,50"))));

        // Detail decrypts data and shows rejection form when INVIATA (ADR-027, ADR-028).
        mvc.perform(get("/banco/rendicontazione/schede/{id}", id).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("RSSMRA80A01F839W")))
                .andExpect(content().string(containsString("Rifiuta scheda")));

        // Banco submits rejection with mandatory reason.
        mvc.perform(post("/banco/rendicontazione/schede/{id}/rifiuta", id)
                        .param("reason", "Le ore prestate non corrispondono al registro")
                        .with(csrf()).with(as(BANCO, Role.BANCO)))
                .andExpect(redirectedUrl("/banco/rendicontazione/schede/" + id));

        // Once RIFIUTATA, the rejection form is hidden and status is Rifiutata.
        mvc.perform(get("/banco/rendicontazione/schede/{id}", id).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Rifiutata")))
                .andExpect(content().string(containsString("Le ore prestate non corrispondono al registro")))
                .andExpect(content().string(not(containsString("Rifiuta scheda e richiedi rettifica"))));

        // The rejected report also surfaces as a notification: badge "1 aggiornamento"
        // on the dashboard card and an entry in the bell dropdown.
        mvc.perform(get("/operatore").with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("rejectedReportsCount", 1L))
                .andExpect(content().string(containsString("1 aggiornamento")))
                .andExpect(content().string(containsString(
                        "Il Banco ha rifiutato la tua scheda trimestrale (2026 – T4)")))
                .andExpect(content().string(containsString(
                        "href=\"/schede/" + id + "/sezioni/1\"")));

        // Operatore sees Rifiutata + reason on /schede, opens prefilled section, corrects and resubmits.
        mvc.perform(get("/schede").with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Rifiutata")))
                .andExpect(content().string(containsString("Le ore prestate non corrispondono al registro")))
                .andExpect(content().string(containsString("Correggi")));

        mvc.perform(get("/schede/{id}/sezioni/3", id).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Le ore prestate non corrispondono al registro")))
                .andExpect(content().string(containsString("value=\"120\"")));

        mvc.perform(section(id, 3).param("hourlyCost", "18.50").param("hours", "110"))
                .andExpect(redirectedUrl("/schede/" + id + "/sezioni/4"));

        mvc.perform(post("/schede/{id}/invia", id).param("conferma", "true")
                        .with(csrf()).with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(redirectedUrl("/schede/" + id + "/ricevuta"));

        // Status returns to INVIATA ("In attesa di valutazione") with updated hours visible to Banco.
        mvc.perform(get("/banco/rendicontazione/schede/{id}", id).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("In attesa di valutazione")))
                .andExpect(content().string(containsString("110")));

        // After resubmission the rejected-report notification/badge are gone.
        mvc.perform(get("/operatore").with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("rejectedReportsCount", 0L))
                .andExpect(content().string(not(containsString("1 aggiornamento"))));
    }

    @Test
    void bancoApprovesReportAndHidesApproveAndRejectActions() throws Exception {
        String id = createAndSubmitReport();

        mvc.perform(post("/banco/rendicontazione/schede/{id}/approva", id)
                        .with(csrf()).with(as(BANCO, Role.BANCO)))
                .andExpect(redirectedUrl("/banco/rendicontazione/schede/" + id));

        mvc.perform(get("/banco/rendicontazione/schede/{id}", id).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Approvata")))
                .andExpect(content().string(not(containsString("Rifiuta scheda e richiedi rettifica"))));
    }

    // AC1: empty rejection reason is blocked and report stays INVIATA.
    @Test
    void emptyRejectionReasonIsBlocked() throws Exception {
        String id = createAndSubmitReport();

        mvc.perform(post("/banco/rendicontazione/schede/{id}/rifiuta", id)
                        .param("reason", "   ")
                        .with(csrf()).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Inserisci la motivazione del rifiuto")))
                .andExpect(content().string(containsString("In attesa di valutazione")));
    }

    // ADR-028: drafts (BOZZA) are invisible to the Banco (404), and non-BANCO roles get 404 on /banco/rendicontazione/**.
    @Test
    void draftIs404ForBancoAndRoutesAre404ForNonBanco() throws Exception {
        String redirect = mvc.perform(post("/schede/nuova").param("periodo", currentPeriod)
                        .with(csrf()).with(as(OPERATORE, Role.OPERATORE)))
                .andReturn().getResponse().getRedirectedUrl();
        String draftId = redirect.split("/")[2];

        mvc.perform(get("/banco/rendicontazione/schede/{id}", draftId).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/banco/rendicontazione/schede/{id}/rifiuta", draftId)
                        .param("reason", "Motivo")
                        .with(csrf()).with(as(BANCO, Role.BANCO)))
                .andExpect(status().isNotFound());

        mvc.perform(get("/banco/rendicontazione").with(as(OPERATORE, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/rendicontazione").with(as(OPT, Role.OPT)))
                .andExpect(status().isNotFound());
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