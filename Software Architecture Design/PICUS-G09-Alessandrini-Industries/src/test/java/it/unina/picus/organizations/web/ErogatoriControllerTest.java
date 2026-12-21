package it.unina.picus.organizations.web;

import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.communications.application.CommunicationService;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.infrastructure.SecurityConfig;
import it.unina.picus.identity.web.RoleBasedSuccessHandler;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.application.ErogatoriFilter;
import it.unina.picus.organizations.application.OrganizationService;
import it.unina.picus.organizations.application.RecipientView;
import it.unina.picus.organizations.domain.Municipality;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ErogatoriController.class)
// The real security rules: /banco/** only for BANCO (ADR-008).
@Import({SecurityConfig.class, RoleBasedSuccessHandler.class})
class ErogatoriControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean OrganizationService service;
    // Needed by UnreadCountAdvice (communications), which @WebMvcTest loads with every controller.
    @MockitoBean CommunicationService communications;
    @MockitoBean CurrentUserProvider currentUser;

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoSeesNameCityAndContactsOfEveryRecipient() throws Exception {
        when(service.search(ErogatoriFilter.empty())).thenReturn(List.of(
                new RecipientView(UUID.randomUUID(), "OPT Caritas Aversa", RecipientType.OPT, "Aversa (CE)",
                        "aversa@opt.it", "081-5550101", List.of("Sostegno psicologico")),
                new RecipientView(UUID.randomUUID(), "Dr. Marco Rossi", RecipientType.OPERATORE, "Aversa (CE)",
                        "rossi@operatore.it", "081-5550303", List.of())));

        mvc.perform(get("/banco/erogatori"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT Caritas Aversa")))
                .andExpect(content().string(containsString("Aversa (CE)")))
                .andExpect(content().string(containsString("aversa@opt.it")))
                .andExpect(content().string(containsString("Sostegno psicologico")))
                .andExpect(content().string(containsString("Dr. Marco Rossi")))
                .andExpect(content().string(containsString("Operatore")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void showsAMessageWhenThereIsNoRecipient() throws Exception {
        when(service.search(ErogatoriFilter.empty())).thenReturn(List.of());

        mvc.perform(get("/banco/erogatori"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nessun OPT o operatore presente.")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void theFilterOffersTheActiveMeasuresAndKeepsTheSelectedOne() throws Exception {
        UUID psicologico = UUID.randomUUID();
        when(service.selectableMeasures()).thenReturn(List.of(
                new MeasureDto(psicologico, "Sostegno psicologico", "Salute e Benessere", "", true),
                new MeasureDto(UUID.randomUUID(), "Tutela legale", "Tutela Diritti e Finanza", "", true)));
        when(service.search(new ErogatoriFilter(psicologico, null, null, null, null, null, null, null)))
                .thenReturn(List.of());

        mvc.perform(get("/banco/erogatori").param("measureId", psicologico.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tutela legale")))
                .andExpect(content().string(containsString("selected=\"selected\">Sostegno psicologico</option>")))
                .andExpect(content().string(containsString("Nessun OPT o operatore trovato per i criteri selezionati.")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void territorialFilterPopulatesMunicipalitiesAndRendersDistanceColumn() throws Exception {
        when(service.selectableMunicipalities()).thenReturn(List.of(
                new Municipality("061005", "Aversa (CE)", 40.9730, 14.2063),
                new Municipality("063049", "Napoli (NA)", 40.8518, 14.2681)));
        when(service.search(new ErogatoriFilter(null, null, null, null, null, null, "061005", 20.0)))
                .thenReturn(List.of(
                        new RecipientView(UUID.randomUUID(), "OPT Caritas Aversa", RecipientType.OPT, "Aversa (CE)",
                                "aversa@opt.it", "081-5550101", List.of("Sostegno psicologico"),
                                List.of(), true, "Disponibile", 0.0),
                        new RecipientView(UUID.randomUUID(), "Avv. Laura Bianchi", RecipientType.OPERATORE, "Napoli (NA)",
                                "bianchi@operatore.it", "081-5550404", List.of(),
                                List.of(), true, "Disponibile", 14.4)));

        mvc.perform(get("/banco/erogatori")
                        .param("municipalityCode", "061005")
                        .param("radiusKm", "20"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Distanza")))
                .andExpect(content().string(containsString("selected=\"selected\">Aversa (CE)</option>")))
                .andExpect(content().string(containsString("Stesso comune")))
                .andExpect(content().string(containsString("14,4 km")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void displaysValidationErrorMessageWhenServiceRejectsTerritorialFilter() throws Exception {
        when(service.search(new ErogatoriFilter(null, null, null, null, null, null, "061005", -5.0)))
                .thenThrow(new IllegalArgumentException("Il raggio in km non può essere negativo"));

        mvc.perform(get("/banco/erogatori")
                        .param("municipalityCode", "061005")
                        .param("radiusKm", "-5"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Il raggio in km non può essere negativo")));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void anOptCannotOpenTheList() throws Exception {
        mvc.perform(get("/banco/erogatori"))
                .andExpect(status().isNotFound());
    }
}
