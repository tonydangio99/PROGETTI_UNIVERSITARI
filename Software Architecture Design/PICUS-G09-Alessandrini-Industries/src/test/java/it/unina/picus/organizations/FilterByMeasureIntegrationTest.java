package it.unina.picus.organizations;

import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US#15, end to end: real security, services, catalog and database. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FilterByMeasureIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired CatalogService catalogService;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;

    private UUID psicologico;

    @BeforeEach
    void catalogAndRecipients() {
        // OrganizationService checks the role of the account with the logged-in email. The email is
        // only used here: the H2 database is shared with the other @SpringBootTest classes.
        identityService.registerUser("filtro.banco@picus.it", "password", Role.BANCO);

        psicologico = catalogService.addMeasure("Supporto Psicologico", "Salute e Benessere", "Colloqui di supporto.");
        UUID legale = catalogService.addMeasure("Tutela legale", "Tutela Diritti e Finanza", "Consulenza legale.");

        recipients.save(recipient("OPT Caritas Aversa", RecipientType.OPT, Set.of(psicologico)));
        recipients.save(recipient("OPT San Vincenzo Napoli", RecipientType.OPT, Set.of(legale)));
        recipients.save(recipient("Dr. Marco Rossi", RecipientType.OPERATORE, Set.of(psicologico)));
        recipients.save(recipient("Avv. Laura Bianchi", RecipientType.OPERATORE, Set.of(legale)));
    }

    private Recipient recipient(String name, RecipientType type, Set<UUID> measures) {
        return new Recipient(UUID.randomUUID(), name, type, "Napoli (NA)", "info@picus.it", null, measures, true);
    }

    @Test
    @DisplayName("Scenario: selecting \"Supporto Psicologico\" shows only the OPT and Operatori offering it")
    @WithMockUser(username = "filtro.banco@picus.it", roles = "BANCO")
    void filterBySupportoPsicologico() throws Exception {
        mvc.perform(get("/banco/erogatori"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT Caritas Aversa")))
                .andExpect(content().string(containsString("OPT San Vincenzo Napoli")))
                .andExpect(content().string(containsString("Dr. Marco Rossi")))
                .andExpect(content().string(containsString("Avv. Laura Bianchi")));

        mvc.perform(get("/banco/erogatori").param("measureId", psicologico.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT Caritas Aversa")))
                .andExpect(content().string(containsString("Dr. Marco Rossi")))
                .andExpect(content().string(not(containsString("OPT San Vincenzo Napoli"))))
                .andExpect(content().string(not(containsString("Avv. Laura Bianchi"))));
    }

    @Test
    @DisplayName("AC1: the drop-down lists only the active measures of the catalog")
    @WithMockUser(username = "filtro.banco@picus.it", roles = "BANCO")
    void dropDownHidesDeactivatedMeasures() throws Exception {
        UUID temporary = catalogService.addMeasure("Misura Temporanea", "Test", "Da disattivare");

        mvc.perform(get("/banco/erogatori"))
                .andExpect(content().string(containsString("Misura Temporanea")));

        catalogService.deactivateMeasure(temporary);

        mvc.perform(get("/banco/erogatori"))
                .andExpect(content().string(not(containsString("Misura Temporanea"))));
    }

    @Test
    @DisplayName("ADR-008: an OPT cannot open the search of the Banco")
    @WithMockUser(username = "filtro.opt@picus.it", roles = "OPT")
    void optIsForbidden() throws Exception {
        mvc.perform(get("/banco/erogatori"))
                .andExpect(status().isNotFound());
    }
}
