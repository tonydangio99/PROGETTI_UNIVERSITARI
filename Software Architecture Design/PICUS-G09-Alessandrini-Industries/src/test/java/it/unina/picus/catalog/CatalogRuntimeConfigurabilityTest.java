package it.unina.picus.catalog;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CatalogRuntimeConfigurabilityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CatalogQueryService catalogQueryService;

    @Test
    void qs26_runtimeCatalogChangesAreImmediatelyVisibleAndPreserveHistoricalReferences() throws Exception {
        Instant start = Instant.now();

        // 1. AGGIUNTA A RUNTIME: l'Amministratore del Banco inserisce una nuova misura
        mockMvc.perform(post("/banco/catalogo")
                        .with(user("banco@picus.it").roles("BANCO"))
                        .with(csrf())
                        .param("name", "Supporto Psicologico")
                        .param("category", "Salute e Benessere")
                        .param("description", "Sportello di ascolto gratuito"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/catalogo"));

        // Visibilità immediata dalla richiesta HTTP successiva (0 riavvii)
        mockMvc.perform(get("/catalogo")
                        .with(user("opt@picus.it").roles("OPT")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Supporto Psicologico")));

        // Simuliamo un modulo consumatore (es. organizations / rendicontazione) che salva l'UUID della misura
        UUID historicalReferenceId = catalogQueryService.findActiveMeasures().stream()
                .filter(m -> m.name().equals("Supporto Psicologico"))
                .map(MeasureDto::id)
                .findFirst()
                .orElseThrow();

        // 2. VALIDAZIONE: una modifica non valida viene respinta senza corrompere i dati esistenti
        mockMvc.perform(post("/banco/catalogo/" + historicalReferenceId + "/edit")
                        .with(user("banco@picus.it").roles("BANCO"))
                        .with(csrf())
                        .param("name", "   ")
                        .param("category", "Salute e Benessere")
                        .param("description", "Descrizione errata"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/catalogo"));

        assertThat(catalogQueryService.findById(historicalReferenceId))
                .isPresent()
                .get()
                .extracting(MeasureDto::name)
                .isEqualTo("Supporto Psicologico");

        // 3. MODIFICA A RUNTIME: aggiornamento con preservazione dello stesso UUID
        mockMvc.perform(post("/banco/catalogo/" + historicalReferenceId + "/edit")
                        .with(user("banco@picus.it").roles("BANCO"))
                        .with(csrf())
                        .param("name", "Supporto Psicologico Avanzato")
                        .param("category", "Salute e Benessere")
                        .param("description", "Sportello potenziato"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/catalogo"));

        // Visibile immediatamente all'OPT nella richiesta successiva
        mockMvc.perform(get("/catalogo")
                        .with(user("opt@picus.it").roles("OPT")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Supporto Psicologico Avanzato")))
                .andExpect(content().string(not(containsString(">Supporto Psicologico<"))));

        // 4. DISATTIVAZIONE LOGICA: rimozione dall'elenco attivo senza effetti collaterali sui riferimenti storici
        mockMvc.perform(post("/banco/catalogo/" + historicalReferenceId + "/deactivate")
                        .with(user("banco@picus.it").roles("BANCO"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/catalogo"));

        // La misura non è più visibile né selezionabile tra quelle attive dalla richiesta successiva
        mockMvc.perform(get("/catalogo")
                        .with(user("opt@picus.it").roles("OPT")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Supporto Psicologico Avanzato"))));

        assertThat(catalogQueryService.isActive(historicalReferenceId)).isFalse();
        assertThat(catalogQueryService.findActiveMeasures())
                .noneMatch(m -> m.id().equals(historicalReferenceId));

        // 0 effetti collaterali: le richieste/rendicontazioni già esistenti risolvono ancora il loro UUID storico
        MeasureDto preservedHistoricalMeasure = catalogQueryService.findById(historicalReferenceId).orElseThrow();
        assertThat(preservedHistoricalMeasure.name()).isEqualTo("Supporto Psicologico Avanzato");
        assertThat(preservedHistoricalMeasure.active()).isFalse();
        assertThat(catalogQueryService.findByIds(Set.of(historicalReferenceId))).hasSize(1);

        // Verifica response measure temporale (< 5 min)
        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofMinutes(5));
    }
}