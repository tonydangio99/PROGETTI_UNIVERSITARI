package it.unina.picus.catalog;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.catalog.application.CatalogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CatalogService catalogService;

    @Autowired
    private CatalogQueryService catalogQueryService;

    @Test
    @WithMockUser(username = "opt@picus.it", roles = "OPT")
    void optUserCanViewActiveMeasuresWithoutAdminControls() throws Exception {
        mockMvc.perform(get("/catalogo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("stylesheet.css")))
                .andExpect(content().string(containsString("Catalogo Misure di Accompagnamento")))
                .andExpect(content().string(containsString("Dichiarazione Misure")))
                .andExpect(content().string(not(containsString("/banco/catalogo"))))
                .andExpect(content().string(not(containsString("editMeasureModal"))));
    }

    @Test
    @WithMockUser(username = "operatore@picus.it", roles = "OPERATORE")
    void operatoreUserSeesItsOwnTopbarAndCatalogWithoutAdminControls() throws Exception {
        mockMvc.perform(get("/catalogo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Catalogo Misure di Accompagnamento")))
                .andExpect(content().string(containsString("Calendario")))
                .andExpect(content().string(containsString("Incarichi")))
                .andExpect(content().string(containsString("Dichiarazione Misure")))
                .andExpect(content().string(not(containsString("/banco/catalogo"))));
    }

    @Test
    @WithMockUser(username = "banco@picus.it", roles = "BANCO")
    void bancoCanViewAddFormAndEditModalOnCatalogPage() throws Exception {
        catalogService.addMeasure("Accoglienza e ascolto", "Accoglienza e Orientamento",
                "Primo contatto, ascolto e valutazione della domanda di aiuto");

        mockMvc.perform(get("/catalogo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Aggiungi Nuova Misura")))
                .andExpect(content().string(containsString("Richieste Ricevute")))
                .andExpect(content().string(containsString("Invia Comunicazione")))
                .andExpect(content().string(containsString("editMeasureModal")))
                .andExpect(content().string(containsString("Salva Modifiche")))
                .andExpect(content().string(containsString("Modifica")))
                .andExpect(content().string(containsString("Disattiva")));
    }

    @Test
    @WithMockUser(username = "banco@picus.it", roles = "BANCO")
    void bancoCanAddNewMeasure() throws Exception {
        mockMvc.perform(post("/banco/catalogo")
                        .with(csrf())
                        .param("name", "Consulenza Legale")
                        .param("category", "Tutela Diritti e Finanza")
                        .param("description", "Supporto legale gratuito"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/catalogo"));

        assertThat(catalogQueryService.findActiveMeasures())
                .anyMatch(m -> m.name().equals("Consulenza Legale") && m.active());
    }

    @Test
    @WithMockUser(username = "banco@picus.it", roles = "BANCO")
    void bancoCanUpdateMeasurePreservingId() throws Exception {
        UUID id = catalogService.addMeasure("Misura Originale", "Salute e Benessere", "Descrizione iniziale");

        mockMvc.perform(post("/banco/catalogo/" + id + "/edit")
                        .with(csrf())
                        .param("name", "Misura Aggiornata")
                        .param("category", "Educazione e Lavoro")
                        .param("description", "Descrizione aggiornata"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/catalogo"));

        MeasureDto updated = catalogQueryService.findById(id).orElseThrow();
        assertThat(updated.id()).isEqualTo(id);
        assertThat(updated.name()).isEqualTo("Misura Aggiornata");
        assertThat(updated.category()).isEqualTo("Educazione e Lavoro");
        assertThat(updated.description()).isEqualTo("Descrizione aggiornata");
    }

    @Test
    @WithMockUser(username = "banco@picus.it", roles = "BANCO")
    void updateWithBlankNameFailsValidationAndPreservesPreviousData() throws Exception {
        UUID id = catalogService.addMeasure("Misura Valida", "Salute e Benessere", "Descrizione");

        mockMvc.perform(post("/banco/catalogo/" + id + "/edit")
                        .with(csrf())
                        .param("name", "   ")
                        .param("category", "Salute e Benessere")
                        .param("description", "Nuova descrizione"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/catalogo"));

        MeasureDto unchanged = catalogQueryService.findById(id).orElseThrow();
        assertThat(unchanged.name()).isEqualTo("Misura Valida");
        assertThat(unchanged.description()).isEqualTo("Descrizione");
    }

    @Test
    @WithMockUser(username = "banco@picus.it", roles = "BANCO")
    void bancoCanDeactivateMeasureWithSoftDelete() throws Exception {
        UUID id = catalogService.addMeasure("Misura Temporanea", "Accoglienza e Orientamento", "Da disattivare");
        assertThat(catalogQueryService.isActive(id)).isTrue();

        mockMvc.perform(post("/banco/catalogo/" + id + "/deactivate")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/catalogo"));

        assertThat(catalogQueryService.isActive(id)).isFalse();
        assertThat(catalogQueryService.findActiveMeasures()).noneMatch(m -> m.id().equals(id));

        MeasureDto archived = catalogQueryService.findById(id).orElseThrow();
        assertThat(archived.active()).isFalse();
    }

    @Test
    @WithMockUser(username = "opt@picus.it", roles = "OPT")
    void nonBancoUserCannotExecuteAdminOperations() throws Exception {
        UUID existingId = catalogService.addMeasure("Misura Protetta", "Salute e Benessere", "Descrizione");

        mockMvc.perform(post("/banco/catalogo")
                        .with(csrf())
                        .param("name", "Tentativo Non Autorizzato")
                        .param("category", "Salute e Benessere"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/banco/catalogo/" + existingId + "/edit")
                        .with(csrf())
                        .param("name", "Modifica Vietata")
                        .param("category", "Salute e Benessere"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/banco/catalogo/" + existingId + "/deactivate")
                        .with(csrf()))
                .andExpect(status().isNotFound());
    }
    
    @Test
    @WithMockUser(username = "opt@picus.it", roles = "OPT")
    void findByIdsReturnsRequestedMeasures() {
        UUID firstId = catalogService.addMeasure("Misura Test Uno", "Salute e Benessere", "Desc 1");
        UUID secondId = catalogService.addMeasure("Misura Test Due", "Educazione e Lavoro", "Desc 2");

        List<MeasureDto> found = catalogQueryService.findByIds(Set.of(firstId, secondId));
        assertThat(found).hasSize(2);
    }
}