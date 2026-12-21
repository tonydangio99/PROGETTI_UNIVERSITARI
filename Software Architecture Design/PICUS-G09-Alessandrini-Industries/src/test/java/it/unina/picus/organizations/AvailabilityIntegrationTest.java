package it.unina.picus.organizations;

import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.AvailabilityReservationService;
import it.unina.picus.organizations.api.RecipientQueryService;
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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AvailabilityIntegrationTest {

    private static final DateTimeFormatter IT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private RecipientRepository recipientRepository;

    @Autowired
    private CatalogService catalogService;

    @Autowired
    private RecipientQueryService recipientQueryService;

    @Autowired
    private AvailabilityReservationService reservationService;

    private UUID psicologicoId;
    private UUID lavoroId;
    private UUID optId;
    private UUID operatorId;

    @BeforeEach
    void setUp() {
        psicologicoId = catalogService.addMeasure(
                "Sostegno psicologico",
                "Salute e Benessere",
                "Sportello psicologico"
        );
        lavoroId = catalogService.addMeasure(
                "Orientamento al lavoro",
                "Educazione e Lavoro",
                "Supporto ricerca lavoro"
        );

        identityService.registerUser("banco.test@picus.it", "password", Role.BANCO);

        optId = identityService.registerUser("opt.test@picus.it", "password", Role.OPT);
        recipientRepository.save(new Recipient(
                optId, "OPT Multi-Misura", RecipientType.OPT,
                "Napoli (NA)", "opt.test@picus.it", "081-000111", Set.of(psicologicoId, lavoroId), true
        ));

        operatorId = identityService.registerUser("operatore.test@picus.it", "password", Role.OPERATORE);
        recipientRepository.save(new Recipient(
                operatorId, "Dr.ssa Giulia Verdi", RecipientType.OPERATORE,
                "Aversa (CE)", "operatore.test@picus.it", "081-000222", Set.of(psicologicoId), true
        ));
    }

    @Test
    void ac1_onlyOptAndOperatoreCanAccessAvailabilityCalendar() throws Exception {
        mockMvc.perform(get("/calendario")
                        .with(user("banco.test@picus.it").roles("BANCO")))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Calendario Disponibilità")));

        mockMvc.perform(get("/calendario")
                        .with(user("operatore.test@picus.it").roles("OPERATORE")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Calendario Disponibilità")));
    }

    @Test
    void optBindsSlotToSpecificMeasureAndBancoFiltersAndViewsMiniCalendar() throws Exception {
        LocalDate futureDate = LocalDate.now().plusDays(5);
        int dayIdx = futureDate.getDayOfMonth() - 1;
        int otherDayIdx = (dayIdx == 0) ? 1 : 0;

        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", lavoroId.toString())
                        .param("date", futureDate.toString())
                        .param("startTime", "09:00")
                        .param("endTime", "13:00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/calendario"))
                .andExpect(flash().attribute("successMessage", "Disponibilità aggiornata correttamente"));

        mockMvc.perform(get("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(futureDate.format(IT_DATE))))
                .andExpect(content().string(containsString("Orientamento al lavoro")))
                .andExpect(content().string(containsString("09:00 - 13:00")));

        mockMvc.perform(get("/banco/erogatori")
                        .with(user("banco.test@picus.it").roles("BANCO"))
                        .param("measureId", lavoroId.toString())
                        .param("availability", "AVAILABLE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT Multi-Misura")));

        mockMvc.perform(get("/banco/erogatori/" + optId + "/calendario")
                        .with(user("banco.test@picus.it").roles("BANCO"))
                        .param("year", String.valueOf(futureDate.getYear()))
                        .param("month", String.valueOf(futureDate.getMonthValue())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipientName").value("OPT Multi-Misura"))
                .andExpect(jsonPath("$.days[" + otherDayIdx + "].status").value("GRAY"))
                .andExpect(jsonPath("$.days[" + dayIdx + "].status").value("GREEN"))
                .andExpect(jsonPath("$.days[" + dayIdx + "].slots[0].measureName").value("Orientamento al lavoro"))
                .andExpect(jsonPath("$.days[" + dayIdx + "].slots[0].booked").value(false));

        UUID slotId = recipientQueryService.findAvailabilitiesByOperatorId(optId).get(0).id();
        reservationService.reserve(optId, slotId, UUID.randomUUID());

        mockMvc.perform(get("/banco/erogatori/" + optId + "/calendario")
                        .with(user("banco.test@picus.it").roles("BANCO"))
                        .param("year", String.valueOf(futureDate.getYear()))
                        .param("month", String.valueOf(futureDate.getMonthValue())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[" + dayIdx + "].status").value("RED"))
                .andExpect(jsonPath("$.days[" + dayIdx + "].slots[0].booked").value(true));
    }

    @Test
    void splitsAvailabilityWindowIntoFixedDurationIntervals() throws Exception {
        LocalDate futureDate = LocalDate.now().plusDays(4);

        mockMvc.perform(post("/calendario")
                        .with(user("operatore.test@picus.it").roles("OPERATORE"))
                        .with(csrf())
                        .param("measureId", psicologicoId.toString())
                        .param("date", futureDate.toString())
                        .param("startTime", "08:30")
                        .param("endTime", "11:30")
                        .param("slotDurationMinutes", "60"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/calendario"));

        var slots = recipientQueryService.findAvailabilitiesByOperatorId(operatorId);
        assertThat(slots).hasSize(3);
        assertThat(slots).extracting(s -> s.startTime() + "-" + s.endTime())
                .containsExactly("08:30-09:30", "09:30-10:30", "10:30-11:30");
    }

    @Test
    void ac2_optAndOperatorCanSelectMultipleDaysOfWeekOverInterval() throws Exception {
        LocalDate nextMonday = LocalDate.now().plusDays(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        LocalDate nextSunday = nextMonday.plusDays(6);

        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", psicologicoId.toString())
                        .param("daysOfWeek", "MONDAY", "WEDNESDAY")
                        .param("rangeStart", nextMonday.toString())
                        .param("rangeEnd", nextSunday.toString())
                        .param("startTime", "09:00")
                        .param("endTime", "13:00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/calendario"));

        assertThat(recipientQueryService.findAvailabilitiesByOperatorId(optId))
                .extracting(slot -> slot.date())
                .containsExactly(nextMonday, nextMonday.plusDays(2));
    }

    @Test
    void ac3_rejectsIllogicalOverlappingOrNonDivisibleSlots() throws Exception {
        LocalDate futureDate = LocalDate.now().plusDays(3);

        // 1. Orario non cadenzato a 15 minuti (es. 15:10)
        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", psicologicoId.toString())
                        .param("date", futureDate.toString())
                        .param("startTime", "15:10")
                        .param("endTime", "16:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("cadenzati a intervalli di 15 minuti")));

        // 2. Fine antecedente a inizio
        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", psicologicoId.toString())
                        .param("date", futureDate.toString())
                        .param("startTime", "18:00")
                        .param("endTime", "14:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("L&#39;ora di fine deve essere successiva all&#39;ora di inizio")));

        // 3. Intervallo non divisibile esattamente per 60 minuti (08:30 - 10:00 = 90 min)
        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", psicologicoId.toString())
                        .param("date", futureDate.toString())
                        .param("startTime", "08:30")
                        .param("endTime", "10:00")
                        .param("slotDurationMinutes", "60"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("non è divisibile esattamente in slot da 60 minuti")));

        // 4. Inserimento valido + sovrapposizione
        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", psicologicoId.toString())
                        .param("date", futureDate.toString())
                        .param("startTime", "09:00")
                        .param("endTime", "13:00"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", lavoroId.toString())
                        .param("date", futureDate.toString())
                        .param("startTime", "12:00")
                        .param("endTime", "15:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("si sovrappone alla disponibilità già registrata")))
                .andExpect(content().string(not(containsString("Disponibilità aggiornata correttamente"))));
    }

    @Test
    void rejectsPastDatesAndPurgesExpiredFreeAndBookedSlotsFromDb() throws Exception {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        LocalDate futureDate = LocalDate.now().plusDays(2);

        // Non è possibile inserire disponibilità in una data passata
        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", psicologicoId.toString())
                        .param("date", yesterday.toString())
                        .param("startTime", "09:00")
                        .param("endTime", "11:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("date passate")))
                .andExpect(content().string(not(containsString("Disponibilità aggiornata correttamente"))));

        // Non è possibile inserire un periodo che inizia nel passato
        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", psicologicoId.toString())
                        .param("daysOfWeek", "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY")
                        .param("rangeStart", yesterday.toString())
                        .param("rangeEnd", futureDate.toString())
                        .param("startTime", "09:00")
                        .param("endTime", "11:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("precedente alla data odierna")));

        // Verifica anche la scadenza infra-giornaliera (es. martedì ore 20:00 -> elimina martedì 10:00 e lunedì)
        AvailabilitySlot mondaySlot = AvailabilitySlot.create(psicologicoId, LocalDate.of(2026, 11, 30), LocalTime.of(14, 0), LocalTime.of(16, 0));
        AvailabilitySlot tuesdayMorningSlot = AvailabilitySlot.create(psicologicoId, LocalDate.of(2026, 12, 1), LocalTime.of(9, 0), LocalTime.of(10, 0));
        AvailabilitySlot tuesdayEveningSlot = AvailabilitySlot.create(psicologicoId, LocalDate.of(2026, 12, 1), LocalTime.of(20, 30), LocalTime.of(22, 0));
        LocalDateTime tuesdayAt20 = LocalDateTime.of(2026, 12, 1, 20, 0);
        assertThat(mondaySlot.isExpiredAt(tuesdayAt20)).isTrue();
        assertThat(tuesdayMorningSlot.isExpiredAt(tuesdayAt20)).isTrue();
        assertThat(tuesdayEveningSlot.isExpiredAt(tuesdayAt20)).isFalse();

        // Persistiamo nel DB uno slot scaduto libero, uno scaduto prenotato e uno futuro
        AvailabilitySlot expiredFree = AvailabilitySlot.create(psicologicoId, yesterday, LocalTime.of(9, 0), LocalTime.of(11, 0));
        AvailabilitySlot expiredBooked = AvailabilitySlot.create(psicologicoId, yesterday, LocalTime.of(14, 0), LocalTime.of(16, 0)).bookedBy(UUID.randomUUID());
        AvailabilitySlot activeFuture = AvailabilitySlot.create(lavoroId, futureDate, LocalTime.of(10, 0), LocalTime.of(12, 0));

        Recipient opt = recipientRepository.findById(optId).orElseThrow();
        opt.addAvailabilities(java.util.List.of(expiredFree, expiredBooked, activeFuture));
        recipientRepository.save(opt);

        // L'accesso al calendario elimina gli slot scaduti (liberi e prenotati) anche dal database
        mockMvc.perform(get("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(futureDate.format(IT_DATE))))
                .andExpect(content().string(not(containsString(yesterday.format(IT_DATE)))));

        Recipient reloaded = recipientRepository.findById(optId).orElseThrow();
        assertThat(reloaded.getAvailabilities())
                .extracting(AvailabilitySlot::id)
                .containsExactly(activeFuture.id());
    }

    @Test
    void bug74_rejectsSingleDateTogetherWithWeekdaysOrPeriod() throws Exception {
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate single = start.plusDays(2);
        LocalDate end = start.plusDays(6);

        // Data specifica + giorni della settimana + periodo: le due modalità sono alternative
        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", psicologicoId.toString())
                        .param("date", single.toString())
                        .param("daysOfWeek", "MONDAY", "WEDNESDAY")
                        .param("rangeStart", start.toString())
                        .param("rangeEnd", end.toString())
                        .param("startTime", "09:00")
                        .param("endTime", "10:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("non entrambi")))
                .andExpect(content().string(not(containsString("Disponibilità aggiornata correttamente"))));

        // Data specifica + periodo senza giorni: anche questo è un input misto
        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", psicologicoId.toString())
                        .param("date", single.toString())
                        .param("rangeStart", start.toString())
                        .param("rangeEnd", end.toString())
                        .param("startTime", "09:00")
                        .param("endTime", "10:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("non entrambi")));

        // Nessuna disponibilità salvata: né la data singola né i giorni multipli
        assertThat(recipientQueryService.findAvailabilitiesByOperatorId(optId)).isEmpty();
    }

    @Test
    void bug74_periodWithoutWeekdaysAsksForAtLeastOneWeekday() throws Exception {
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = start.plusDays(6);

        mockMvc.perform(post("/calendario")
                        .with(user("opt.test@picus.it").roles("OPT"))
                        .with(csrf())
                        .param("measureId", psicologicoId.toString())
                        .param("rangeStart", start.toString())
                        .param("rangeEnd", end.toString())
                        .param("startTime", "09:00")
                        .param("endTime", "10:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Selezionare almeno un giorno della settimana")))
                .andExpect(content().string(not(containsString("Selezionare una data specifica oppure uno o più giorni"))));

        assertThat(recipientQueryService.findAvailabilitiesByOperatorId(optId)).isEmpty();
    }
}