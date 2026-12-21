package it.unina.picus.organizations;

import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.AvailabilitySlot;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US#9: l'OPT o l'Operatore dichiara dalla pagina dedicata le misure del catalogo che offre,
 * e la ricerca di OPT/Operatori del Banco ne tiene conto subito.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DeclareOfferedMeasuresIntegrationTest {

    private static final String BANCO_EMAIL = "banco.offerta@picus.it";
    private static final String OPT_EMAIL = "sede.offerta@opt.it";
    private static final String OPERATORE_EMAIL = "operatore.offerta@picus.it";
    private static final String OPT_NAME = "OPT Sede Dichiarante Caserta";
    private static final String OPERATORE_NAME = "Dott.ssa Offerta Ferrara";

    @Autowired MockMvc mvc;
    @Autowired CatalogService catalogService;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;

    private UUID psicologico;
    private UUID legale;
    private UUID optId;

    @BeforeEach
    void setUp() {
        psicologico = catalogService.addMeasure("Supporto Psicologico", "Salute e Benessere", "Colloqui di supporto.");
        legale = catalogService.addMeasure("Tutela legale", "Tutela Diritti e Finanza", "Consulenza legale.");
        identityService.registerUser(BANCO_EMAIL, "password", Role.BANCO);
        optId = identityService.registerUser(OPT_EMAIL, "password", Role.OPT);
    }

    /**
     * Crea il profilo dell'OPT. Va chiamato una sola volta per test: un secondo salvataggio di un
     * {@code new Recipient} con lo stesso id verrebbe trattato da JPA come un nuovo inserimento.
     */
    private void givenOpt(Set<UUID> measures, Set<AvailabilitySlot> slots) {
        recipients.save(new Recipient(optId, OPT_NAME, RecipientType.OPT, "Caserta (CE)", OPT_EMAIL, null,
                measures, slots, true));
    }

    private Recipient opt() {
        return recipients.findById(optId).orElseThrow();
    }

    private static RequestPostProcessor as(String email, Role role) {
        return user(email).roles(role.name());
    }

    private static AvailabilitySlot slotNextWeek(UUID measureId) {
        return AvailabilitySlot.create(measureId, LocalDate.now().plusDays(7), LocalTime.of(10, 0), LocalTime.of(11, 0));
    }

    private void declare(String email, Role role, UUID... measureIds) throws Exception {
        var request = post("/dichiarazione-misure").with(csrf()).with(as(email, role));
        for (UUID measureId : measureIds) {
            request.param("measureIds", measureId.toString());
        }
        mvc.perform(request)
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dichiarazione-misure#misure-offerte"))
                .andExpect(flash().attributeExists("measuresSuccessMessage"));
    }

    private String bancoSearch(UUID measureId) throws Exception {
        return mvc.perform(get("/banco/erogatori").with(as(BANCO_EMAIL, Role.BANCO))
                        .param("measureId", measureId.toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Tag della casella relativa alla misura indicata, nella sezione "Misure offerte". */
    private static String checkboxOf(String html, UUID measureId) {
        int value = html.indexOf("value=\"" + measureId + "\"");
        assertThat(value).as("casella della misura %s", measureId).isPositive();
        return html.substring(html.lastIndexOf("<input", value), html.indexOf(">", value) + 1);
    }

    @Test
    @DisplayName("AC1: l'OPT vede l'elenco completo del catalogo, con spuntate le misure che offre già")
    void optSeesTheWholeCatalogWithItsMeasuresChecked() throws Exception {
        givenOpt(Set.of(psicologico), Set.of());
        // The declaration lives on its own page, no longer inside the personal area.
        mvc.perform(get("/area-personale").with(as(OPT_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Misure offerte"))));
        String html = mvc.perform(get("/dichiarazione-misure").with(as(OPT_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Misure offerte")))
                .andExpect(content().string(containsString("Supporto Psicologico")))
                .andExpect(content().string(containsString("Tutela legale")))
                .andExpect(content().string(containsString("Salva misure offerte")))
                .andExpect(content().string(containsString("Dichiarazione Misure")))
                .andExpect(content().string(not(containsString("Richiedi una misura"))))
                .andReturn().getResponse().getContentAsString();

        assertThat(checkboxOf(html, psicologico)).contains("name=\"measureIds\"").contains("checked");
        assertThat(checkboxOf(html, legale)).contains("name=\"measureIds\"").doesNotContain("checked");
    }

    @Test
    @DisplayName("AC2 + AC3 (esempio della issue): spunta \"Tutela legale\", Aggiorna Profilo, e la sede compare subito nella ricerca del Banco")
    void tickingAMeasureMakesTheSiteAppearInTheBancoSearch() throws Exception {
        givenOpt(Set.of(psicologico), Set.of());
        assertThat(bancoSearch(legale)).doesNotContain(OPT_NAME);

        declare(OPT_EMAIL, Role.OPT, psicologico, legale);

        assertThat(opt().getOfferedMeasureIds()).isEqualTo(Set.of(psicologico, legale));
        assertThat(bancoSearch(legale)).contains(OPT_NAME);
        assertThat(bancoSearch(psicologico)).contains(OPT_NAME);
    }

    @Test
    @DisplayName("AC2 + AC3: togliendo la spunta la sede non compare più nella ricerca per quella misura")
    void untickingAMeasureRemovesTheSiteFromTheBancoSearch() throws Exception {
        givenOpt(Set.of(psicologico), Set.of());
        assertThat(bancoSearch(psicologico)).contains(OPT_NAME);

        declare(OPT_EMAIL, Role.OPT, legale);

        assertThat(opt().getOfferedMeasureIds()).isEqualTo(Set.of(legale));
        assertThat(bancoSearch(psicologico)).doesNotContain(OPT_NAME);
        assertThat(bancoSearch(legale)).contains(OPT_NAME);
    }

    @Test
    @DisplayName("AC2: anche l'Operatore dichiara le misure offerte dalla pagina dedicata")
    void operatoreCanDeclareItsMeasures() throws Exception {
        UUID operatoreId = identityService.registerUser(OPERATORE_EMAIL, "password", Role.OPERATORE);
        recipients.save(new Recipient(operatoreId, OPERATORE_NAME, RecipientType.OPERATORE, "Napoli (NA)",
                OPERATORE_EMAIL, null, Set.of(), true));

        mvc.perform(get("/dichiarazione-misure").with(as(OPERATORE_EMAIL, Role.OPERATORE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Misure offerte")));

        declare(OPERATORE_EMAIL, Role.OPERATORE, legale);

        assertThat(recipients.findById(operatoreId).orElseThrow().getOfferedMeasureIds()).isEqualTo(Set.of(legale));
        assertThat(bancoSearch(legale)).contains(OPERATORE_NAME);
    }

    @Test
    @DisplayName("Togliendo una misura si eliminano le disponibilità libere a calendario per quella misura")
    void removingAMeasureDeletesItsFreeSlots() throws Exception {
        givenOpt(Set.of(psicologico, legale), Set.of(slotNextWeek(psicologico)));

        declare(OPT_EMAIL, Role.OPT, legale);

        assertThat(opt().getAvailabilities()).isEmpty();
    }

    @Test
    @DisplayName("Una misura con appuntamenti già fissati non si può togliere: messaggio e profilo invariato")
    void aMeasureWithABookedAppointmentCannotBeRemoved() throws Exception {
        givenOpt(Set.of(psicologico), Set.of(slotNextWeek(psicologico).bookedBy(UUID.randomUUID())));

        mvc.perform(post("/dichiarazione-misure").with(csrf()).with(as(OPT_EMAIL, Role.OPT))
                        .param("measureIds", legale.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("measuresErrorMessage", containsString("Supporto Psicologico")))
                .andExpect(flash().attribute("measuresErrorMessage", containsString("appuntamenti già fissati")));

        assertThat(opt().getOfferedMeasureIds()).isEqualTo(Set.of(psicologico));
        assertThat(opt().getAvailabilities()).hasSize(1);
    }

    @Test
    @DisplayName("Una misura disattivata nel catalogo non si può scegliere")
    void aDeactivatedMeasureCannotBeDeclared() throws Exception {
        givenOpt(Set.of(psicologico), Set.of());
        UUID temporary = catalogService.addMeasure("Misura Temporanea Offerta", "Test", "Da disattivare");
        catalogService.deactivateMeasure(temporary);

        mvc.perform(post("/dichiarazione-misure").with(csrf()).with(as(OPT_EMAIL, Role.OPT))
                        .param("measureIds", temporary.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("measuresErrorMessage"));

        assertThat(opt().getOfferedMeasureIds()).isEqualTo(Set.of(psicologico));
    }

    @Test
    @DisplayName("Le misure già offerte e poi disattivate nel catalogo restano invariate dopo il salvataggio")
    void deactivatedMeasuresAlreadyOfferedAreKept() throws Exception {
        UUID temporary = catalogService.addMeasure("Misura Temporanea Offerta", "Test", "Da disattivare");
        givenOpt(Set.of(psicologico, temporary), Set.of());
        catalogService.deactivateMeasure(temporary);

        mvc.perform(get("/dichiarazione-misure").with(as(OPT_EMAIL, Role.OPT)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Misura Temporanea Offerta"))));

        declare(OPT_EMAIL, Role.OPT, legale);

        assertThat(opt().getOfferedMeasureIds()).isEqualTo(Set.of(legale, temporary));
    }

    @Test
    @DisplayName("Nessuna casella spuntata: l'OPT non offre più nessuna misura")
    void emptySelectionClearsTheOfferedMeasures() throws Exception {
        givenOpt(Set.of(psicologico), Set.of());
        declare(OPT_EMAIL, Role.OPT);

        assertThat(opt().getOfferedMeasureIds()).isEmpty();
        assertThat(bancoSearch(psicologico)).doesNotContain(OPT_NAME);
    }

    @Test
    @DisplayName("Il Banco non ha la pagina e non può dichiarare misure offerte")
    void bancoCannotDeclareOfferedMeasures() throws Exception {
        givenOpt(Set.of(psicologico), Set.of());
        mvc.perform(get("/area-personale").with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Misure offerte"))));
        mvc.perform(get("/dichiarazione-misure").with(as(BANCO_EMAIL, Role.BANCO)))
                .andExpect(status().is4xxClientError());

        mvc.perform(post("/dichiarazione-misure").with(csrf()).with(as(BANCO_EMAIL, Role.BANCO))
                        .param("measureIds", legale.toString()))
                .andExpect(status().is4xxClientError());

        assertThat(opt().getOfferedMeasureIds()).isEqualTo(Set.of(psicologico));
    }
}
