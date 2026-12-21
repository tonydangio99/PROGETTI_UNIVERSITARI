package it.unina.picus.organizations;

import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.AvailabilitySlot;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.junit.jupiter.api.BeforeEach;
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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BancoAvailabilityFilterIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private RecipientRepository recipientRepository;

    @Autowired
    private CatalogService catalogService;

    private UUID supportoPsicologicoId;
    private UUID tutelaLegaleId;

    @BeforeEach
    void setUp() {
        supportoPsicologicoId = catalogService.addMeasure(
                "Supporto Psicologico",
                "Salute e Benessere",
                "Sportello psicologico"
        );
        tutelaLegaleId = catalogService.addMeasure(
                "Tutela Legale",
                "Tutela Diritti e Finanza",
                "Consulenza legale"
        );

        LocalDate futureSlotDate = LocalDate.now().plusDays(3);

        identityService.registerUser("banco.filter@picus.it", "password", Role.BANCO);

        // 1. OPT disponibile su Supporto Psicologico
        UUID optDisponibileId = identityService.registerUser("opt.disp@picus.it", "password", Role.OPT);
        recipientRepository.save(new Recipient(
                optDisponibileId, "OPT Caritas Disponibile", RecipientType.OPT,
                "Aversa (CE)", "opt.disp@picus.it", "081-111111",
                Set.of(supportoPsicologicoId),
                Set.of(AvailabilitySlot.create(supportoPsicologicoId, futureSlotDate, LocalTime.of(9, 0), LocalTime.of(13, 0))),
                false, false, true
        ));

        // 2. OPT con indisponibilità temporanea su Supporto Psicologico
        UUID optIndisponibileId = identityService.registerUser("opt.indisp@picus.it", "password", Role.OPT);
        recipientRepository.save(new Recipient(
                optIndisponibileId, "OPT San Vincenzo Indisponibile", RecipientType.OPT,
                "Napoli (NA)", "opt.indisp@picus.it", "081-222222",
                Set.of(supportoPsicologicoId), Set.of(), true, false, true
        ));

        // 3. OPT senza alcuna fascia oraria registrata su Supporto Psicologico
        UUID optSenzaFasceId = identityService.registerUser("opt.nofasce@picus.it", "password", Role.OPT);
        recipientRepository.save(new Recipient(
                optSenzaFasceId, "OPT Senza Fasce Orarie", RecipientType.OPT,
                "Napoli (NA)", "opt.nofasce@picus.it", "081-222333",
                Set.of(supportoPsicologicoId), Set.of(), false, false, true
        ));

        // 4. Operatore disponibile con fascia oraria su Supporto Psicologico
        UUID opDisponibileId = identityService.registerUser("op.disp@picus.it", "password", Role.OPERATORE);
        recipientRepository.save(new Recipient(
                opDisponibileId, "Dr. Marco Disponibile", RecipientType.OPERATORE,
                "Aversa (CE)", "op.disp@picus.it", "081-333333",
                Set.of(supportoPsicologicoId),
                Set.of(AvailabilitySlot.create(supportoPsicologicoId, futureSlotDate, LocalTime.of(9, 0), LocalTime.of(13, 0))),
                false, false, true
        ));

        // 5. Operatore che ha raggiunto il limite di incarichi su Supporto Psicologico
        UUID opLimiteId = identityService.registerUser("op.limite@picus.it", "password", Role.OPERATORE);
        recipientRepository.save(new Recipient(
                opLimiteId, "Dr.ssa Elena Limite Raggiunto", RecipientType.OPERATORE,
                "Caserta (CE)", "op.limite@picus.it", "081-444444",
                Set.of(supportoPsicologicoId),
                Set.of(AvailabilitySlot.create(supportoPsicologicoId, futureSlotDate, LocalTime.of(9, 0), LocalTime.of(13, 0))),
                false, true, true
        ));

        // 6. OPT disponibile ma su un'altra misura (Tutela Legale) -> escluso dall'AND con Supporto Psicologico
        UUID optAltraMisuraId = identityService.registerUser("opt.legale@picus.it", "password", Role.OPT);
        recipientRepository.save(new Recipient(
                optAltraMisuraId, "OPT Tutela Legale", RecipientType.OPT,
                "Salerno (SA)", "opt.legale@picus.it", "081-555555",
                Set.of(tutelaLegaleId),
                Set.of(AvailabilitySlot.create(tutelaLegaleId, futureSlotDate, LocalTime.of(9, 0), LocalTime.of(13, 0))),
                false, false, true
        ));
    }

    @Test
    void ac1_searchPageIncludesAvailabilityFilterOptions() throws Exception {
        mockMvc.perform(get("/banco/erogatori")
                        .with(user("banco.filter@picus.it").roles("BANCO")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"availability\"")))
                .andExpect(content().string(containsString("Disponibile")))
                .andExpect(content().string(containsString("Non disponibile")));
    }

    @Test
    void bddAndAc2_combinesMeasureAndOnlyAvailableInAndHidingUnavailableOptAndOperatori() throws Exception {
        mockMvc.perform(get("/banco/erogatori")
                        .with(user("banco.filter@picus.it").roles("BANCO"))
                        .param("measureId", supportoPsicologicoId.toString())
                        .param("availability", "AVAILABLE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT Caritas Disponibile")))
                .andExpect(content().string(containsString("Dr. Marco Disponibile")))
                .andExpect(content().string(not(containsString("OPT San Vincenzo Indisponibile"))))
                .andExpect(content().string(not(containsString("OPT Senza Fasce Orarie"))))
                .andExpect(content().string(not(containsString("Dr.ssa Elena Limite Raggiunto"))))
                .andExpect(content().string(not(containsString("OPT Tutela Legale"))));
    }

    @Test
    void ac1AndAc2_canFilterByUnavailableStatusCombinedWithMeasure() throws Exception {
        mockMvc.perform(get("/banco/erogatori")
                        .with(user("banco.filter@picus.it").roles("BANCO"))
                        .param("measureId", supportoPsicologicoId.toString())
                        .param("availability", "UNAVAILABLE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT San Vincenzo Indisponibile")))
                .andExpect(content().string(containsString("OPT Senza Fasce Orarie")))
                .andExpect(content().string(containsString("Nessuna fascia oraria")))
                .andExpect(content().string(containsString("Dr.ssa Elena Limite Raggiunto")))
                .andExpect(content().string(not(containsString("OPT Caritas Disponibile"))))
                .andExpect(content().string(not(containsString("Dr. Marco Disponibile"))));
    }

    @Test
    void rejectsFilterTimesNotAlignedTo15MinuteSteps() throws Exception {
        mockMvc.perform(get("/banco/erogatori")
                        .with(user("banco.filter@picus.it").roles("BANCO"))
                        .param("startTime", "15:10")
                        .param("endTime", "16:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("cadenzati a intervalli di 15 minuti")));
    }
}