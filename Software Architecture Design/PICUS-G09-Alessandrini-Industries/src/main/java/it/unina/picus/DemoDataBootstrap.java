package it.unina.picus;

import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.application.OrganizationService;
import it.unina.picus.organizations.domain.AvailabilitySlot;
import it.unina.picus.organizations.domain.Municipality;
import it.unina.picus.organizations.domain.MunicipalityRepository;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.requests.domain.Assignment;
import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.ServiceRequest;
import it.unina.picus.requests.domain.ServiceRequestRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Demo data for manual testing, shared by all modules: each module adds its own
 * data here.
 * Loaded only with the dev profile (H2) or the demo profile (e.g. prod,demo on
 * PostgreSQL),
 * so tests and other environments start with an empty database.
 * On a persistent database the data is inserted only the first time.
 */
@Configuration
@Profile({ "dev", "demo" })
public class DemoDataBootstrap {

    /**
     * Demo only: placeholder assignment that occupies some slots, so the calendar
     * shows booked ones (ADR-020).
     */
    private static final UUID DEMO_BOOKING = UUID.fromString("00000000-0000-0000-0000-00000000d3e0");

    @Bean
    CommandLineRunner initDemoData(CatalogService catalogService,
            IdentityService identityService,
            RecipientRepository recipientRepository,
            MunicipalityRepository municipalityRepository,
            ServiceRequestRepository requestRepository,
            OrganizationService organizationService) {
        return args -> {
            backfillMissingMunicipalityCodes(recipientRepository, municipalityRepository);
            backfillDemoOperatorCategories(recipientRepository);
            organizationService.purgeAllExpiredAvailabilities();
            if (identityService.findByEmail("admin@banco.it").isPresent()) {
                return;
            }

            // --- Accoglienza e Orientamento ---
            UUID accoglienza = catalogService.addMeasure(
                    "Accoglienza e ascolto",
                    "Accoglienza e Orientamento",
                    "Primo contatto, ascolto e valutazione della domanda di aiuto.");

            UUID orientamentoServizi = catalogService.addMeasure(
                    "Informazione consulenza e orientamento",
                    "Accoglienza e Orientamento",
                    "Orientamento alla rete territoriale dei servizi e informazione sulle procedure.");

            UUID accompagnamento = catalogService.addMeasure(
                    "Accompagnamento ai servizi",
                    "Accoglienza e Orientamento",
                    "Sostegno all'accesso ai servizi e lavoro di rete con i soggetti locali.");

            // --- Salute e Benessere ---
            UUID psicologico = catalogService.addMeasure(
                    "Sostegno psicologico",
                    "Salute e Benessere",
                    "Supporto psicologico, anche a distanza quando appropriato.");

            UUID alimentare = catalogService.addMeasure(
                    "Educativa alimentare",
                    "Salute e Benessere",
                    "Promozione di comportamenti alimentari corretti e consapevoli.");

            UUID medica = catalogService.addMeasure(
                    "Prima assistenza medica",
                    "Salute e Benessere",
                    "Assistenza medica qualificata, farmaci e servizi ambulatoriali.");

            UUID supportoAlimentare = catalogService.addMeasure(
                    "Supporto alimentare",
                    "Salute e Benessere",
                    "120kg di massa magra");

            // --- Educazione e Lavoro ---
            UUID scolastico = catalogService.addMeasure(
                    "Sostegno scolastico",
                    "Educazione e Lavoro",
                    "Supporto a bambini e ragazzi nelle attività di studio.");

            UUID educativoAdulti = catalogService.addMeasure(
                    "Sostegno educativo agli adulti",
                    "Educazione e Lavoro",
                    "Attività educative rivolte a persone adulte.");

            UUID lavoro = catalogService.addMeasure(
                    "Orientamento alla ricerca di lavoro",
                    "Educazione e Lavoro",
                    "Supporto per curriculum, candidature, colloqui e accesso alle opportunità di impiego.");

            // --- Tutela Diritti e Finanza ---
            UUID bilancio = catalogService.addMeasure(
                    "Gestione del bilancio familiare",
                    "Tutela Diritti e Finanza",
                    "Consulenza per la pianificazione e la gestione delle spese.");

            UUID legale = catalogService.addMeasure(
                    "Tutela legale",
                    "Tutela Diritti e Finanza",
                    "Consulenza per la tutela dei diritti di cittadinanza sociale.");

            LocalDate baseDate = LocalDate.now().plusDays(1);

            // --- Account Banco (password: "password") ---
            identityService.registerUser("admin@banco.it", "password", Role.BANCO);

            // =========================================================================
            // 4 OPT (3 disponibili con slot da 1 ora + 1 non disponibile)
            // =========================================================================
            UUID caritas = identityService.registerUser("aversa@opt.it", "password", Role.OPT);
            recipientRepository.save(new Recipient(caritas, "OPT Caritas Aversa", RecipientType.OPT,
                    null, null, null, null, null, null, "01234567897", null,
                    "Aversa (CE)", "061005", "Via Roma 1, 81031 Aversa (CE)", "aversa@opt.it", "081-5550101",
                    Set.of(accoglienza, psicologico, lavoro),
                    mergeSlots(
                            hourlySlots(psicologico, baseDate.plusDays(1), 9, 0, 2), // 09:00-10:00, 10:00-11:00
                            hourlySlots(lavoro, baseDate.plusDays(1), 14, 0, 3), // 14:00-15:00, 15:00-16:00,
                                                                                 // 16:00-17:00
                            hourlySlots(accoglienza, baseDate.plusDays(3), 9, 30, 3) // 09:30-10:30, 10:30-11:30,
                                                                                     // 11:30-12:30
            ),
                    false, false, true, null));

            UUID sanVincenzo = identityService.registerUser("napoli@opt.it", "password", Role.OPT);
            recipientRepository.save(new Recipient(sanVincenzo, "OPT San Vincenzo Napoli", RecipientType.OPT,
                    null, null, null, null, null, null, "02012345670", null,
                    "Napoli (NA)", "063049", "Via Sanità 88, 80136 Napoli (NA)", "napoli@opt.it", "081-5550202",
                    Set.of(accoglienza, orientamentoServizi, legale),
                    mergeSlots(
                            hourlySlots(orientamentoServizi, baseDate.plusDays(2), 10, 0, 3), // 10:00-11:00,
                                                                                              // 11:00-12:00,
                                                                                              // 12:00-13:00
                            hourlySlots(legale, baseDate.plusDays(4), 15, 0, 3) // 15:00-16:00, 16:00-17:00, 17:00-18:00
            ),
                    false, false, true, null));

            UUID croceRossa = identityService.registerUser("salerno@opt.it", "password", Role.OPT);
            recipientRepository.save(new Recipient(croceRossa, "OPT Croce Rossa Salerno", RecipientType.OPT,
                    null, null, null, null, null, null, "03123456786", null,
                    "Salerno (SA)", "065116", "Via Roberto il Guiscardo 10, 84121 Salerno (SA)", "salerno@opt.it", "089-5550303",
                    Set.of(accompagnamento, medica, alimentare),
                    mergeSlots(
                            hourlySlots(medica, baseDate.plusDays(1), 9, 0, 3), // 09:00-10:00, 10:00-11:00, 11:00-12:00
                            hourlySlots(alimentare, baseDate.plusDays(2), 14, 30, 2) // 14:30-15:30, 15:30-16:30
            ),
                    false, false, true, null));

            // Non disponibile (nessuna fascia oraria registrata)
            UUID centroSolidale = identityService.registerUser("caserta@opt.it", "password", Role.OPT);
            recipientRepository.save(new Recipient(centroSolidale, "OPT Centro Solidale Caserta", RecipientType.OPT,
                    null, null, null, null, null, null, "04234567891", null,
                    "Caserta (CE)", "061022", "Via Mazzocchi 3, 81100 Caserta (CE)", "caserta@opt.it", "0823-5550404",
                    Set.of(scolastico, educativoAdulti, bilancio),
                    Set.of(),
                    false, false, true, null));

            // =========================================================================
            // 3 OPERATORI INTERNI (slot cadenzati a 1 ora)
            // =========================================================================
            UUID rossi = identityService.registerUser("rossi@operatore.it", "password", Role.OPERATORE);
            recipientRepository.save(demoOperator(rossi, "Dr. Marco Rossi", OperatorCategory.INTERNO_BANCO,
                    "Aversa (CE)", "061005", "rossi@operatore.it", "081-5550505",
                    Set.of(accoglienza, psicologico),
                    Set.of(
                            AvailabilitySlot.create(psicologico, baseDate, LocalTime.of(8, 30), LocalTime.of(9, 30))
                                    .bookedBy(DEMO_BOOKING),
                            AvailabilitySlot.create(psicologico, baseDate, LocalTime.of(9, 30), LocalTime.of(10, 30)),
                            AvailabilitySlot.create(psicologico, baseDate, LocalTime.of(12, 30), LocalTime.of(13, 30)),
                            AvailabilitySlot.create(psicologico, baseDate, LocalTime.of(13, 30), LocalTime.of(14, 30)),
                            AvailabilitySlot
                                    .create(accoglienza, baseDate.plusDays(2), LocalTime.of(9, 0), LocalTime.of(10, 0))
                                    .bookedBy(DEMO_BOOKING),
                            AvailabilitySlot
                                    .create(accoglienza, baseDate.plusDays(2), LocalTime.of(10, 0), LocalTime.of(11, 0))
                                    .bookedBy(DEMO_BOOKING)),
                    new DemoPersonalData("Marco", "Rossi", "M", "Aversa (CE)",
                            LocalDate.of(1980, 1, 1), "RSSMRA80A01A512T",
                            "IT37X0542811101000000000001", "Via Roma 12, 81031 Aversa (CE)")));

            UUID esposito = identityService.registerUser("esposito@operatore.it", "password", Role.OPERATORE);
            recipientRepository.save(
                    demoOperator(esposito, "Dott.ssa Chiara Esposito", OperatorCategory.INTERNO_BANCO,
                            "Napoli (NA)", "063049", "esposito@operatore.it", "081-5550606",
                            Set.of(orientamentoServizi, accompagnamento, bilancio),
                            mergeSlots(
                                    hourlySlots(orientamentoServizi, baseDate.plusDays(1), 9, 0, 3), // 09:00-10:00,
                                                                                                     // 10:00-11:00,
                                                                                                     // 11:00-12:00
                                    hourlySlots(accompagnamento, baseDate.plusDays(3), 10, 0, 3), // 10:00-11:00,
                                                                                                  // 11:00-12:00,
                                                                                                  // 12:00-13:00
                                    hourlySlots(bilancio, baseDate.plusDays(4), 14, 0, 2) // 14:00-15:00, 15:00-16:00
            ),
                    new DemoPersonalData("Chiara", "Esposito", "F", "Napoli (NA)",
                            LocalDate.of(1985, 3, 15), "ESPCHR85C55F839F",
                            "IT10X0542811101000000000002", "Via Toledo 45, 80132 Napoli (NA)")));

            UUID deLuca = identityService.registerUser("deluca@operatore.it", "password", Role.OPERATORE);
            recipientRepository.save(
                    demoOperator(deLuca, "Dott. Luca De Luca", OperatorCategory.INTERNO_BANCO,
                            "Napoli (NA)", "063049", "deluca@operatore.it", "081-5550707",
                            Set.of(scolastico, educativoAdulti, lavoro),
                            mergeSlots(
                                    hourlySlots(educativoAdulti, baseDate.plusDays(2), 9, 30, 3), // 09:30-10:30,
                                                                                                  // 10:30-11:30,
                                                                                                  // 11:30-12:30
                                    hourlySlots(lavoro, baseDate.plusDays(4), 10, 0, 3) // 10:00-11:00, 11:00-12:00,
                                                                                        // 12:00-13:00
            ),
                    new DemoPersonalData("Luca", "De Luca", "M", "Aversa (CE)",
                            LocalDate.of(1990, 7, 22), "DLCLCN90L22A512Z",
                            "IT80X0542811101000000000003", "Via Domenico Cirillo 8, 81031 Aversa (CE)")));

            // =========================================================================
            // 4 OPERATORI ESTERNI PAGATI DAL BANCO (slot cadenzati a 1 ora)
            // =========================================================================
            UUID bianchi = identityService.registerUser("bianchi@operatore.it", "password", Role.OPERATORE);
            recipientRepository.save(
                    demoOperator(bianchi, "Avv. Laura Bianchi", OperatorCategory.ESTERNO_BANCO,
                            "Napoli (NA)", "063049", "bianchi@operatore.it", "081-5550808",
                            Set.of(legale, lavoro, bilancio),
                            mergeSlots(
                                    hourlySlots(legale, baseDate.plusDays(1), 15, 0, 3), // 15:00-16:00, 16:00-17:00,
                                                                                         // 17:00-18:00
                                    hourlySlots(bilancio, baseDate.plusDays(3), 9, 0, 2) // 09:00-10:00, 10:00-11:00
            ),
                    new DemoPersonalData("Laura", "Bianchi", "F", "Napoli (NA)",
                            LocalDate.of(1988, 11, 5), "BNCLRA88S45F839L",
                            "IT53X0542811101000000000004", "Via dei Fiorentini 21, 80133 Napoli (NA)")));

            UUID ferrara = identityService.registerUser("ferrara@operatore.it", "password", Role.OPERATORE);
            recipientRepository.save(
                    demoOperator(ferrara, "Dott.ssa Giulia Ferrara", OperatorCategory.ESTERNO_BANCO,
                            "Salerno (SA)", "065116", "ferrara@operatore.it", "089-5550909",
                            Set.of(medica, alimentare),
                            mergeSlots(
                                    hourlySlots(medica, baseDate.plusDays(2), 8, 30, 3), // 08:30-09:30, 09:30-10:30,
                                                                                         // 10:30-11:30
                                    hourlySlots(alimentare, baseDate.plusDays(4), 15, 0, 2) // 15:00-16:00, 16:00-17:00
            ),
                    new DemoPersonalData("Giulia", "Ferrara", "F", "Salerno (SA)",
                            LocalDate.of(1992, 5, 18), "FRRGLI92E58H703N",
                            "IT26X0542811101000000000005", "Corso Vittorio Emanuele 102, 84121 Salerno (SA)")));

            UUID moretti = identityService.registerUser("moretti@operatore.it", "password", Role.OPERATORE);
            recipientRepository.save(
                    demoOperator(moretti, "Dott. Andrea Moretti", OperatorCategory.ESTERNO_BANCO,
                            "Benevento (BN)", "062008", "moretti@operatore.it", "0824-5551010",
                            Set.of(psicologico, educativoAdulti, scolastico),
                            mergeSlots(
                                    hourlySlots(psicologico, baseDate.plusDays(2), 14, 0, 3), // 14:00-15:00,
                                                                                              // 15:00-16:00,
                                                                                              // 16:00-17:00
                                    hourlySlots(scolastico, baseDate.plusDays(5), 15, 30, 2) // 15:30-16:30, 16:30-17:30
            ),
                    new DemoPersonalData("Andrea", "Moretti", "M", "Benevento (BN)",
                            LocalDate.of(1978, 9, 30), "MRTNDR78P30A783U",
                            "IT96X0542811101000000000006", "Via Pasquale Bray 5, 82100 Benevento (BN)")));

            UUID alessandrini = identityService.registerUser("alessandrini@operatore.it", "password", Role.OPERATORE);
            recipientRepository.save(
                    demoOperator(alessandrini, "Simone Alessandrini", OperatorCategory.ESTERNO_BANCO,
                            "Napoli (NA)", "063049", "alessandrini@operatore.it", "081-5551111",
                            Set.of(supportoAlimentare),
                            mergeSlots(hourlySlots(supportoAlimentare, baseDate.plusDays(3), 16, 0, 2)),
                    new DemoPersonalData("Simone", "Alessandrini", "M", "Napoli (NA)",
                            LocalDate.of(1995, 2, 14), "LSSSMN95B14F839L",
                            "IT69X0542811101000000000007", "Via Scarlatti 18, 80127 Napoli (NA)"))); // 16:00-17:00,
                                                                                                          // 17:00-18:00

            // =========================================================================
            // 1 OPERATORE ESTERNO NON PAGATO DAL BANCO (ESTERNO_OPT, senza IBAN)
            // =========================================================================
            UUID conti = identityService.registerUser("conti@operatore.it", "password", Role.OPERATORE);
            recipientRepository.save(
                    demoOperator(conti, "Dott.ssa Elena Conti", OperatorCategory.ESTERNO_OPT,
                            "Avellino (AV)", "064008", "conti@operatore.it", "0825-5551212",
                            Set.of(accoglienza, accompagnamento),
                            mergeSlots(
                                    hourlySlots(accoglienza, baseDate.plusDays(1), 10, 0, 2), // 10:00-11:00, 11:00-12:00
                                    hourlySlots(accompagnamento, baseDate.plusDays(3), 15, 0, 2) // 15:00-16:00,
                                                                                                 // 16:00-17:00
                            ),
                            new DemoPersonalData("Elena", "Conti", "F", "Avellino (AV)",
                                    LocalDate.of(1991, 4, 12), "CNTLNE91D52A509K",
                                    null, "Corso Vittorio Emanuele 50, 83100 Avellino (AV)")));

            // --- Richieste di servizio (US#35): una per ogni caso visibile al Banco ---
            Instant t0 = Instant.now().minusSeconds(86400);

            // Da assegnare: mai proposta a un erogatore.
            requestRepository.save(ServiceRequest.submit(caritas, legale, BeneficiaryType.NUCLEO, 4, t0));

            // Ancora da assegnare: il Dr. Rossi ha rifiutato (US#68), lo storico lo mostra.
            ServiceRequest declined = ServiceRequest.submit(caritas, psicologico, BeneficiaryType.PERSONA, null,
                    t0.plusSeconds(3600));
            Assignment toRossi = declined.assignTo(rossi, t0.plusSeconds(7200));
            declined.declineAssignment(toRossi.getId(), "Sede momentaneamente satura", t0.plusSeconds(10800));
            requestRepository.save(declined);

            // Proposta all'Avv. Bianchi, in attesa della sua risposta (la vede in
            // /incarichi).
            ServiceRequest proposed = ServiceRequest.submit(sanVincenzo, lavoro, BeneficiaryType.PERSONA, null,
                    t0.plusSeconds(14400));
            proposed.assignTo(bianchi, t0.plusSeconds(18000));
            requestRepository.save(proposed);

            // Rifiutata dal Banco con motivazione (US#39).
            ServiceRequest rejected = ServiceRequest.submit(sanVincenzo, psicologico, BeneficiaryType.NUCLEO, 2,
                    t0.plusSeconds(21600));
            rejected.reject("Misura già attiva per lo stesso nucleo presso un'altra sede", t0.plusSeconds(25200));
            requestRepository.save(rejected);
        };
    }

    private static List<AvailabilitySlot> hourlySlots(UUID measureId, LocalDate date, int startHour, int startMinute,
            int hours) {
        List<AvailabilitySlot> slots = new ArrayList<>(hours);
        LocalTime cursor = LocalTime.of(startHour, startMinute);
        for (int i = 0; i < hours; i++) {
            LocalTime next = cursor.plusHours(1);
            slots.add(AvailabilitySlot.create(measureId, date, cursor, next));
            cursor = next;
        }
        return slots;
    }

    @SafeVarargs
    private static Set<AvailabilitySlot> mergeSlots(List<AvailabilitySlot>... groups) {
        return Stream.of(groups)
                .flatMap(List::stream)
                .collect(Collectors.toSet());
    }

    /** Personal details of a demo Operatore, so its profile (and the first section of a
     *  quarterly report prefilled from it, ADR-026) is complete like a real one. */
    private record DemoPersonalData(String firstName, String lastName, String gender,
                                    String birthPlace, LocalDate birthDate,
                                    String taxCode, String iban, String address) {
    }

    private static Recipient demoOperator(UUID id,
                                          String name,
                                          OperatorCategory category,
                                          String city,
                                          String municipalityCode,
                                          String contactEmail,
                                          String phone,
                                          Set<UUID> offeredMeasureIds,
                                          Set<AvailabilitySlot> availabilities,
                                          DemoPersonalData personal) {
        return new Recipient(id, name, RecipientType.OPERATORE, category,
                personal.firstName(), personal.lastName(), personal.gender(),
                personal.birthPlace(), personal.birthDate(), personal.taxCode(), personal.iban(),
                city, municipalityCode, personal.address(), contactEmail, phone,
                offeredMeasureIds, availabilities, false, false, true, null);
    }

    private void backfillDemoOperatorCategories(RecipientRepository recipientRepository) {
        for (Recipient r : recipientRepository.findAllActive()) {
            if (r.getType() != RecipientType.OPERATORE || r.getOperatorCategory() != null || r.getName() == null) {
                continue;
            }
            String trimmed = r.getName().trim();
            OperatorCategory category = null;
            String cleanName = null;
            if (trimmed.endsWith("(Operatore Interno)")) {
                category = OperatorCategory.INTERNO_BANCO;
                cleanName = trimmed.substring(0, trimmed.length() - "(Operatore Interno)".length()).trim();
            } else if (trimmed.endsWith("(Operatore Esterno)")) {
                category = OperatorCategory.ESTERNO_BANCO;
                cleanName = trimmed.substring(0, trimmed.length() - "(Operatore Esterno)".length()).trim();
            }
            if (category != null && !cleanName.isBlank()) {
                recipientRepository.save(new Recipient(
                        r.getId(), cleanName, r.getType(), category,
                        r.getFirstName(), r.getLastName(), r.getGender(), r.getBirthPlace(),
                        r.getBirthDate(), r.getTaxCode(), r.getIban(),
                        r.getCity(), r.getMunicipalityCode(), r.getAddress(),
                        r.getContactEmail(), r.getPhone(),
                        r.getOfferedMeasureIds(), r.getAvailabilities(),
                        r.isTemporarilyUnavailable(), r.isAssignmentLimitReached(),
                        r.isActive(), r.getVersion()));
            }
        }
    }

    private void backfillMissingMunicipalityCodes(RecipientRepository recipientRepository,
            MunicipalityRepository municipalityRepository) {
        Map<String, String> istatByCityName = municipalityRepository.findAll().stream()
                .collect(Collectors.toMap(
                        m -> m.name().toLowerCase(Locale.ROOT),
                        Municipality::istatCode,
                        (a, b) -> a));
        if (istatByCityName.isEmpty()) {
            return;
        }
        for (Recipient recipient : recipientRepository.findAllActive()) {
            if ((recipient.getMunicipalityCode() == null || recipient.getMunicipalityCode().isBlank())
                    && recipient.getCity() != null) {
                String code = istatByCityName.get(recipient.getCity().trim().toLowerCase(Locale.ROOT));
                if (code != null) {
                    recipientRepository.save(new Recipient(
                            recipient.getId(),
                            recipient.getName(),
                            recipient.getType(),
                            recipient.getCity(),
                            code,
                            recipient.getContactEmail(),
                            recipient.getPhone(),
                            recipient.getOfferedMeasureIds(),
                            recipient.getAvailabilities(),
                            recipient.isTemporarilyUnavailable(),
                            recipient.isAssignmentLimitReached(),
                            recipient.isActive(),
                            recipient.getVersion()));
                }
            }
        }
    }
}