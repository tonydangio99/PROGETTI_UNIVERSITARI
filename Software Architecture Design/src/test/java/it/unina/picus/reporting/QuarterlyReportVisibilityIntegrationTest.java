package it.unina.picus.reporting;

import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US#117 AC1 (visibility part): only an Operatore funded by the Banco (category requiring an
 * IBAN) sees the quarterly-report card/link in dashboard and navbar. An ESTERNO_OPT operator
 * does not. The direct /schede access is still allowed for now: no server-side block yet.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class QuarterlyReportVisibilityIntegrationTest {

    private static final String INTERNO = "vis.interno@picus.it";
    private static final String ESTERNO_BANCO = "vis.esternobanco@picus.it";
    private static final String ESTERNO_OPT = "vis.esternoopt@picus.it";

    @Autowired MockMvc mvc;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;

    @BeforeEach
    void setUp() {
        registerOperator(INTERNO, OperatorCategory.INTERNO_BANCO, "IT69X0542811101000000000007");
        registerOperator(ESTERNO_BANCO, OperatorCategory.ESTERNO_BANCO, "IT69X0542811101000000000007");
        registerOperator(ESTERNO_OPT, OperatorCategory.ESTERNO_OPT, null);
    }

    private void registerOperator(String email, OperatorCategory category, String iban) {
        UUID id = identityService.registerUser(email, "password", Role.OPERATORE);
        recipients.save(new Recipient(id, email, RecipientType.OPERATORE, category,
                "Mario", "Rossi", "M", "Napoli (NA)", LocalDate.of(1980, 1, 1),
                "RSSMRA80A01F839W", iban, "Napoli (NA)", "063049", email, "081-5550000",
                Set.of(), Set.of(), false, false, true, null));
    }

    private static RequestPostProcessor as(String email) {
        return user(email).roles(Role.OPERATORE.name());
    }

    @Test
    void bancoFundedOperatorsSeeQuarterlyReportCardAndLink() throws Exception {
        for (String email : new String[] {INTERNO, ESTERNO_BANCO}) {
            mvc.perform(get("/operatore/dashboard").with(as(email)))
                    .andExpect(status().isOk())
                    .andExpect(model().attribute("canAccessQuarterlyReports", true))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/schede\"")));
        }
    }

    @Test
    void esternoOptOperatorDoesNotSeeQuarterlyReportCardOrLink() throws Exception {
        mvc.perform(get("/operatore/dashboard").with(as(ESTERNO_OPT)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canAccessQuarterlyReports", false))
                .andExpect(content().string(not(org.hamcrest.Matchers.containsString("href=\"/schede\""))));

        // Per ora nessun blocco lato server: l'accesso diretto resta possibile (solo UI nascosta).
        mvc.perform(get("/schede").with(as(ESTERNO_OPT)))
                .andExpect(status().isOk());
    }
}
