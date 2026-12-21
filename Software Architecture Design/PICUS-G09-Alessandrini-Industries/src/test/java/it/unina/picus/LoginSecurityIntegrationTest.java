package it.unina.picus;

import it.unina.picus.identity.api.CurrentUserProvider;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class LoginSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private CurrentUserProvider currentUserProvider;

    @Autowired
    private RecipientRepository recipientRepository;

    // The demo data is gone (DemoDataBootstrap removed), so the test creates its own accounts.
    // The Spring context and the H2 database are shared between tests: register each account once.
    @BeforeEach
    void registerAccounts() {
        registerOnce("admin@banco.it", Role.BANCO);
        registerOnce("aversa@opt.it", Role.OPT);
    }

    private void registerOnce(String email, Role role) {
        try {
            identityService.registerUser(email, "password", role);
        } catch (IllegalArgumentException alreadyRegistered) {
            // registered by a previous test
        }
    }

    @Test
    void optLogin_redirectsToOptDashboard_andHidesBancoSections() throws Exception {
        mockMvc.perform(formLogin("/login").user("aversa@opt.it").password("password"))
                .andExpect(authenticated().withRoles("OPT"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/opt"));

        mockMvc.perform(get("/opt").with(user("aversa@opt.it").roles("OPT")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Dichiarazione")))
                .andExpect(content().string(not(containsString("Ricerca OPT"))));
    }

    @Test
    void bancoLogin_redirectsToBancoDashboard() throws Exception {
        mockMvc.perform(formLogin("/login").user("admin@banco.it").password("password"))
                .andExpect(authenticated().withRoles("BANCO"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco"));
    }

    @Test
    @WithMockUser(username = "aversa@opt.it", roles = "OPT")
    void optUserAccessingBancoUrl_isForbidden() throws Exception {
        mockMvc.perform(get("/banco"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/banco/erogatori"))
                .andExpect(status().isNotFound());
    }

    @Test
    void accountIsLockedAfterFiveConsecutiveFailedAttempts() throws Exception {
        String testEmail = "locktest@opt.it";
        identityService.registerUser(testEmail, "password", Role.OPT);

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(formLogin("/login").user(testEmail).password("wrong-password"))
                    .andExpect(unauthenticated())
                    .andExpect(redirectedUrl("/login?error"));
        }

        // Anche con la password corretta, al 6° tentativo l'account risulta bloccato
        mockMvc.perform(formLogin("/login").user(testEmail).password("password"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?locked"));
    }

    @Test
    @WithMockUser(username = "aversa@opt.it", roles = "OPT")
    void currentUserProvider_returnsAuthenticatedUserDetails() {
        assertNotNull(currentUserProvider.currentUserId());
        assertEquals(Role.OPT, currentUserProvider.currentRole());
    }

    @Test
    void loginPageAndStaticAssets_arePubliclyAccessible() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/stylesheet.css")))
                .andExpect(content().string(containsString("/images/picus-logo.png")))
                .andExpect(content().string(containsString("/images/image.png")))
                .andExpect(content().string(containsString("/images/layer-1.png")))
                .andExpect(content().string(containsString("/images/alessandrini-emblem.png")))
                .andExpect(content().string(containsString("/images/alessandrini-emblem-dark.png")))
                .andExpect(content().string(containsString("/images/fondazione-cariplo.png")))
                .andExpect(content().string(containsString("/images/cdo-opere-sociali.png")));

        mockMvc.perform(get("/css/stylesheet.css"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(".brand-picus")));

        mockMvc.perform(get("/images/image.png"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/images/layer-1.png"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/images/alessandrini-emblem.png"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/images/alessandrini-emblem-dark.png"))
                .andExpect(status().isOk());

        // PWA: manifest standalone (niente barra URL da installata) e service worker pubblici
        mockMvc.perform(get("/manifest.webmanifest"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/manifest+json"))
                .andExpect(content().string(containsString("\"display\": \"standalone\"")));
        mockMvc.perform(get("/service-worker.js"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/javascript"));
        mockMvc.perform(get("/offline.html"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void internalServerErrorShowsStyled500PageNotWhitelabel() throws Exception {
        mockMvc.perform(get("/error").header("Accept", "text/html"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(containsString("Errore 500")))
                .andExpect(content().string(containsString("Errore interno del server")))
                .andExpect(content().string(not(containsString("Whitelabel"))));

        for (String asset : new String[]{
                "/images/picus-logo.png",
                "/images/card-comunicazioni.jpg",
                "/images/card-catalogo.png",
                "/images/card-calendario.jpg",
                "/images/card-misure-opt.jpg",
                "/images/card-storico-comunicazioni.webp",
                "/images/card-scheda-trimestrale.jpg",
                "/images/card-erogatori.jpg",
                "/images/card-richieste-ricevute.png",
                "/images/card-incarichi.jpg",
                "/images/fondazione-cariplo.png",
                "/images/cdo-opere-sociali.png"
        }) {
            mockMvc.perform(get(asset))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void allRolesGetNewDashboardWithRoleSpecificCardsAndDropdown() throws Exception {
        registerOnce("rossi@operatore.it", Role.OPERATORE);
        // US#117 AC1: the quarterly-report card shows only to a Banco-funded Operatore
        // (category requiring an IBAN), so this dashboard operator needs that Recipient.
        UUID rossiId = identityService.findByEmail("rossi@operatore.it").orElseThrow().id();
        if (recipientRepository.findById(rossiId).isEmpty()) {
            recipientRepository.save(new Recipient(rossiId, "Mario Rossi", RecipientType.OPERATORE,
                    OperatorCategory.INTERNO_BANCO, "Mario", "Rossi", "M", "Napoli (NA)",
                    LocalDate.of(1980, 1, 1), "RSSMRA80A01F839W", "IT69X0542811101000000000007",
                    "Napoli (NA)", "063049", "rossi@operatore.it", "081-5550000",
                    Set.of(), Set.of(), false, false, true, null));
        }

        mockMvc.perform(formLogin("/login").user("rossi@operatore.it").password("password"))
                .andExpect(authenticated().withRoles("OPERATORE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/operatore"));

        mockMvc.perform(get("/operatore").with(user("rossi@operatore.it").roles("OPERATORE")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"dashboard-body\"")))
                .andExpect(content().string(containsString("Comunicazioni dal Banco")))
                .andExpect(content().string(containsString("Catalogo Misure")))
                .andExpect(content().string(containsString("Calendario")))
                .andExpect(content().string(containsString("Incarichi")))
                .andExpect(content().string(containsString("href=\"/incarichi\"")))
                .andExpect(content().string(containsString("/images/card-incarichi.jpg")))
                .andExpect(content().string(containsString("/images/card-scheda-trimestrale.jpg")))
                .andExpect(content().string(containsString("Dichiarazione Misure")))
                .andExpect(content().string(containsString("href=\"/dichiarazione-misure\"")))
                .andExpect(content().string(containsString("/images/card-misure-opt.jpg")))
                .andExpect(content().string(not(containsString("Le mie richieste"))))
                .andExpect(content().string(not(containsString("Invia una nuova comunicazione"))))
                .andExpect(content().string(not(containsString("Richieste Ricevute"))))
                .andExpect(content().string(containsString("id=\"userProfileDropdown\"")))
                .andExpect(content().string(containsString("id=\"mobileNavToggle\"")))
                .andExpect(content().string(containsString("id=\"mobileNavDrawer\"")))
                .andExpect(content().string(containsString("Ruolo attivo")))
                // With a categorized Recipient the dropdown shows the category label (RecipientNameAdvice).
                .andExpect(content().string(containsString(OperatorCategory.INTERNO_BANCO.getLabel())))
                .andExpect(content().string(containsString("action=\"/logout\"")));

        mockMvc.perform(get("/opt").with(user("aversa@opt.it").roles("OPT")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"dashboard-body\"")))
                .andExpect(content().string(containsString("Comunicazioni dal Banco")))
                .andExpect(content().string(containsString("Catalogo Misure")))
                .andExpect(content().string(containsString("Dichiarazione Misure")))
                .andExpect(content().string(containsString("href=\"/dichiarazione-misure\"")))
                .andExpect(content().string(containsString("/images/card-misure-opt.jpg")))
                .andExpect(content().string(containsString("Calendario")))
                .andExpect(content().string(containsString("href=\"/calendario\"")))
                .andExpect(content().string(containsString("/images/card-calendario.jpg")))
                .andExpect(content().string(containsString("Le mie richieste")))
                .andExpect(content().string(containsString("href=\"/richieste\"")))
                .andExpect(content().string(containsString("/images/card-richieste-ricevute.png")))
                .andExpect(content().string(containsString("Incarichi")))
                .andExpect(content().string(containsString("href=\"/incarichi\"")))
                .andExpect(content().string(containsString("/images/card-incarichi.jpg")))
                .andExpect(content().string(not(containsString("Ricerca OPT"))))
                .andExpect(content().string(not(containsString("Richieste Ricevute"))))
                .andExpect(content().string(containsString("id=\"userProfileDropdown\"")))
                .andExpect(content().string(containsString("Ruolo attivo")))
                .andExpect(content().string(containsString(Role.OPT.getLabel())))
                .andExpect(content().string(containsString("action=\"/logout\"")));

        mockMvc.perform(get("/banco").with(user("admin@banco.it").roles("BANCO")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"dashboard-body\"")))
                .andExpect(content().string(containsString("Invia una nuova comunicazione")))
                .andExpect(content().string(containsString("Catalogo Misure")))
                .andExpect(content().string(containsString("Storico delle Comunicazioni")))
                .andExpect(content().string(containsString("Ricerca OPT ed Erogatori")))
                .andExpect(content().string(containsString("Richieste Ricevute")))
                .andExpect(content().string(containsString("href=\"/banco/richieste\"")))
                .andExpect(content().string(containsString("/images/card-richieste-ricevute.png")))
                .andExpect(content().string(containsString("/images/card-storico-comunicazioni.webp")))
                .andExpect(content().string(containsString("/images/card-scheda-trimestrale.jpg")))
                .andExpect(content().string(containsString("/images/card-erogatori.jpg")))
                .andExpect(content().string(not(containsString("Comunicazioni dal Banco"))))
                .andExpect(content().string(not(containsString("Calendario"))))
                .andExpect(content().string(not(containsString("Dichiarazione Misure"))))
                .andExpect(content().string(not(containsString("Le mie richieste"))))
                .andExpect(content().string(not(containsString("Incarichi"))))
                .andExpect(content().string(containsString("id=\"userProfileDropdown\"")))
                .andExpect(content().string(containsString("Ruolo attivo")))
                .andExpect(content().string(containsString(Role.BANCO.getLabel())))
                .andExpect(content().string(containsString("action=\"/logout\"")));
    }
}
