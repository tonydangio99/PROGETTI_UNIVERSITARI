package it.unina.picus.organizations;

import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.AvailabilitySlot;
import it.unina.picus.organizations.domain.MunicipalityRepository;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.organizations.infrastructure.CampaniaMunicipalityDatasetLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US#18: end-to-end tests for territorial distance/radius filtering and ISTAT dataset loading. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TerritoryFilterIntegrationTest {

    /** Always in the future: "available" means a slot that has not ended yet, so a fixed date expires. */
    private static final LocalDate SLOT_DATE = LocalDate.now().plusDays(7);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private RecipientRepository recipientRepository;

    @Autowired
    private MunicipalityRepository municipalityRepository;

    @Autowired
    private CampaniaMunicipalityDatasetLoader datasetLoader;

    @Autowired
    private CatalogService catalogService;

    private UUID psicologicoId;
    private UUID legaleId;

    @BeforeEach
    void setUp() {
        psicologicoId = catalogService.addMeasure(
                "Sostegno Psicologico Territorio",
                "Salute e Benessere",
                "Sportello psicologico"
        );
        legaleId = catalogService.addMeasure(
                "Tutela Legale Territorio",
                "Tutela Diritti e Finanza",
                "Consulenza legale"
        );

        identityService.registerUser("banco.territorio@picus.it", "password", Role.BANCO);

        // Provider in Napoli (063049)
        UUID napoliOptId = identityService.registerUser("napoli.terr@picus.it", "password", Role.OPT);
        recipientRepository.save(new Recipient(
                napoliOptId,
                "OPT Napoli Centro",
                RecipientType.OPT,
                "Napoli (NA)",
                "063049",
                "napoli.terr@picus.it",
                "081-700001",
                Set.of(psicologicoId),
                Set.of(AvailabilitySlot.create(psicologicoId, SLOT_DATE, LocalTime.of(9, 0), LocalTime.of(12, 0))),
                true
        ));

        // Provider in Aversa (061005) — "Comune A" in BDD scenario
        UUID aversaOptId = identityService.registerUser("aversa.terr@picus.it", "password", Role.OPT);
        recipientRepository.save(new Recipient(
                aversaOptId,
                "OPT Aversa Solidale",
                RecipientType.OPT,
                "Aversa (CE)",
                "061005",
                "aversa.terr@picus.it",
                "081-700002",
                Set.of(psicologicoId),
                Set.of(AvailabilitySlot.create(psicologicoId, SLOT_DATE, LocalTime.of(9, 0), LocalTime.of(12, 0))),
                true
        ));

        // Provider in Salerno (065116) — beyond 20 km from Aversa/Napoli
        UUID salernoOpId = identityService.registerUser("salerno.terr@picus.it", "password", Role.OPERATORE);
        recipientRepository.save(new Recipient(
                salernoOpId,
                "Dr. Salerno Lontano",
                RecipientType.OPERATORE,
                "Salerno (SA)",
                "065116",
                "salerno.terr@picus.it",
                "089-700003",
                Set.of(psicologicoId),
                Set.of(AvailabilitySlot.create(psicologicoId, SLOT_DATE, LocalTime.of(9, 0), LocalTime.of(12, 0))),
                true
        ));

        // Provider in Aversa offering another measure (Tutela Legale)
        UUID aversaLegaleId = identityService.registerUser("aversa.legale@picus.it", "password", Role.OPERATORE);
        recipientRepository.save(new Recipient(
                aversaLegaleId,
                "Avv. Aversa Legale",
                RecipientType.OPERATORE,
                "Aversa (CE)",
                "061005",
                "aversa.legale@picus.it",
                "081-700004",
                Set.of(legaleId),
                Set.of(AvailabilitySlot.create(legaleId, SLOT_DATE, LocalTime.of(9, 0), LocalTime.of(12, 0))),
                true
        ));

        // Legacy provider without municipalityCode
        UUID legacyId = identityService.registerUser("legacy.terr@picus.it", "password", Role.OPT);
        recipientRepository.save(new Recipient(
                legacyId,
                "OPT Storica Senza Comune",
                RecipientType.OPT,
                "Campania",
                "legacy.terr@picus.it",
                null,
                Set.of(psicologicoId),
                true
        ));
    }

    @Test
    @DisplayName("ISTAT dataset loads once on startup and is idempotent")
    void campaniaDatasetIsLoadedAndIdempotent() {
        long countBefore = municipalityRepository.count();
        assertThat(countBefore).isGreaterThan(150);
        assertThat(municipalityRepository.findByIstatCode("063049"))
                .isPresent()
                .get()
                .extracting(m -> m.name())
                .isEqualTo("Napoli (NA)");
        assertThat(municipalityRepository.findByIstatCode("061005")).isPresent();

        datasetLoader.loadIfEmpty();
        assertThat(municipalityRepository.count()).isEqualTo(countBefore);
    }

    @Test
    @DisplayName("BDD US#18: selecting Comune A (Aversa) places Comune A providers first, sorted by distance")
    void bdd_referenceMunicipalityOrdersSameCityFirstAndLegacyLast() throws Exception {
        String html = mockMvc.perform(get("/banco/erogatori")
                        .with(user("banco.territorio@picus.it").roles("BANCO"))
                        .param("municipalityCode", "061005"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Stesso comune")))
                .andExpect(content().string(containsString("OPT Aversa Solidale")))
                .andExpect(content().string(containsString("OPT Napoli Centro")))
                .andExpect(content().string(containsString("Dr. Salerno Lontano")))
                .andExpect(content().string(containsString("OPT Storica Senza Comune")))
                .andReturn().getResponse().getContentAsString();

        int posAversa = html.indexOf("OPT Aversa Solidale");
        int posNapoli = html.indexOf("OPT Napoli Centro");
        int posSalerno = html.indexOf("Dr. Salerno Lontano");
        int posLegacy = html.indexOf("OPT Storica Senza Comune");

        assertThat(posAversa).isLessThan(posNapoli);
        assertThat(posNapoli).isLessThan(posSalerno);
        assertThat(posSalerno).isLessThan(posLegacy);
    }

    @Test
    @DisplayName("AC2: combines territorial radius with measure and availability filters")
    void ac2_combinesRadiusMeasureAndAvailability() throws Exception {
        mockMvc.perform(get("/banco/erogatori")
                        .with(user("banco.territorio@picus.it").roles("BANCO"))
                        .param("measureId", psicologicoId.toString())
                        .param("availability", "AVAILABLE")
                        .param("municipalityCode", "061005")
                        .param("radiusKm", "20"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT Aversa Solidale")))
                .andExpect(content().string(containsString("OPT Napoli Centro")))
                .andExpect(content().string(not(containsString("Dr. Salerno Lontano"))))
                .andExpect(content().string(not(containsString("Avv. Aversa Legale"))))
                .andExpect(content().string(not(containsString("OPT Storica Senza Comune"))));
    }

    @Test
    @DisplayName("Rejects negative radius or unknown municipality code with user-visible error message")
    void rejectsInvalidTerritorialParameters() throws Exception {
        mockMvc.perform(get("/banco/erogatori")
                        .with(user("banco.territorio@picus.it").roles("BANCO"))
                        .param("municipalityCode", "061005")
                        .param("radiusKm", "-10"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Il raggio in km non può essere negativo")));

        mockMvc.perform(get("/banco/erogatori")
                        .with(user("banco.territorio@picus.it").roles("BANCO"))
                        .param("municipalityCode", "000000"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Comune di riferimento non valido")));
    }
}
