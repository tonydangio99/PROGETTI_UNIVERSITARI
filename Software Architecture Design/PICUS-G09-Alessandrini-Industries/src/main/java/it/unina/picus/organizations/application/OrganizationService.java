package it.unina.picus.organizations.application;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.AvailabilityReservationService;
import it.unina.picus.organizations.api.AvailabilitySlotDto;
import it.unina.picus.organizations.api.GeoPointDto;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientPersonalData;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.AvailabilitySlot;
import it.unina.picus.organizations.domain.GeoDistance;
import it.unina.picus.organizations.domain.Municipality;
import it.unina.picus.organizations.domain.MunicipalityRepository;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrganizationService implements RecipientQueryService, AvailabilityReservationService {

    private static final Logger log = LoggerFactory.getLogger(OrganizationService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final long MAX_RANGE_DAYS = 90;

    private final RecipientRepository recipientRepository;
    private final MunicipalityRepository municipalityRepository;
    private final CatalogQueryService catalogQueryService;
    private final CurrentUserProvider currentUserProvider;

    public OrganizationService(RecipientRepository recipientRepository,
                               MunicipalityRepository municipalityRepository,
                               CatalogQueryService catalogQueryService,
                               CurrentUserProvider currentUserProvider) {
        this.recipientRepository = recipientRepository;
        this.municipalityRepository = municipalityRepository;
        this.catalogQueryService = catalogQueryService;
        this.currentUserProvider = currentUserProvider;
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecipientDto> findAllActive() {
        return recipientRepository.findAllActive().stream().map(this::toDto).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecipientDto> findActiveByMeasure(UUID measureId) {
        return recipientRepository.findActiveByOfferedMeasureId(measureId).stream().map(this::toDto).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RecipientDto> findByUserId(UUID userId) {
        return recipientRepository.findById(userId)
                .filter(Recipient::isActive)
                .map(this::toDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RecipientPersonalData> findPersonalDataByUserId(UUID userId) {
        return recipientRepository.findById(userId)
                .filter(Recipient::isActive)
                .map(r -> new RecipientPersonalData(
                        r.getFirstName(),
                        r.getLastName(),
                        r.getBirthPlace(),
                        r.getBirthDate(),
                        r.getTaxCode()));
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> findOfferedMeasureIdsByUserId(UUID userId) {
        return recipientRepository.findById(userId)
                .filter(Recipient::isActive)
                .map(r -> new HashSet<>(r.getOfferedMeasureIds()))
                .orElseGet(HashSet::new);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> findOfferedMeasureIdsDuring(UUID userId, LocalDate fromInclusive, LocalDate toExclusive) {
        return recipientRepository.findById(userId)
                .filter(Recipient::isActive)
                .map(r -> {
                    Set<UUID> ids = new HashSet<>(r.getOfferedMeasureIds());
                    ids.addAll(recipientRepository.findHistoricallyOfferedMeasureIdsDuring(
                            userId, fromInclusive, toExclusive));
                    return ids;
                })
                .orElseGet(HashSet::new);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecipientDto> findByIds(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return recipientRepository.findAllActive().stream()
                .filter(r -> ids.contains(r.getId()))
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> findDisplayNamesByIds(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return recipientRepository.findAllByIds(ids).stream()
                .collect(Collectors.toMap(Recipient::getId, Recipient::getName, (a, b) -> a));
    }

    @Override
    @Transactional
    public List<AvailabilitySlotDto> findAvailabilitiesByOperatorId(UUID recipientId) {
        LocalDateTime now = LocalDateTime.now();
        return recipientRepository.findById(recipientId)
                .filter(Recipient::isActive)
                .map(r -> {
                    purgeAndPersistExpiredSlots(r, now);
                    Map<UUID, String> measureNames = resolveMeasureNames(r.getAvailabilities());
                    return r.getSortedAvailabilities().stream()
                            .map(slot -> toSlotDto(slot, measureNames))
                            .toList();
                })
                .orElse(List.of());
    }

    @Override
    @Transactional
    public List<RecipientDto> findAvailableOperators(LocalDate date, LocalTime startTime, LocalTime endTime) {
        validateTimeWindow(startTime, endTime);
        LocalDateTime now = LocalDateTime.now();
        List<Recipient> active = recipientRepository.findAllActive();
        purgeAndPersistExpiredSlots(active, now);
        return active.stream()
                .filter(r -> r.getType() == RecipientType.OPERATORE)
                .filter(r -> r.matchesAvailability(null, Boolean.TRUE, date, startTime, endTime))
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> findCitiesByIds(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> cities = new HashMap<>();
        for (UUID id : ids) {
            recipientRepository.findById(id)
                    .ifPresent(r -> cities.put(id, r.getCity()));
        }
        return cities;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> findPhonesByIds(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> phones = new HashMap<>();
        for (UUID id : ids) {
            recipientRepository.findById(id)
                    .filter(r -> r.getPhone() != null && !r.getPhone().isBlank())
                    .ifPresent(r -> phones.put(id, r.getPhone()));
        }
        return phones;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Double> findDistancesFromRequester(UUID requesterId, Set<UUID> candidateIds) {
        if (requesterId == null || candidateIds == null || candidateIds.isEmpty()) {
            return Map.of();
        }
        Set<UUID> ids = new HashSet<>(candidateIds);
        ids.add(requesterId);
        Map<UUID, Municipality> municipalities = resolveMunicipalities(ids);
        Municipality reference = municipalities.get(requesterId);
        if (reference == null) {
            return Map.of();
        }
        Map<UUID, Double> distances = new HashMap<>();
        for (UUID candidateId : candidateIds) {
            Municipality candidate = municipalities.get(candidateId);
            if (candidate != null) {
                distances.put(candidateId, reference.distanceKmTo(candidate));
            }
        }
        return distances;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, GeoPointDto> findCoordinatesByIds(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, GeoPointDto> coordinates = new HashMap<>();
        resolveMunicipalities(ids).forEach((id, m) -> coordinates.put(id, new GeoPointDto(m.latitude(), m.longitude())));
        return coordinates;
    }

    /** Comune di ciascun soggetto (codice ISTAT, poi nome della città); assenti quelli non riconoscibili. */
    private Map<UUID, Municipality> resolveMunicipalities(Set<UUID> ids) {
        Map<String, Municipality> municipalitiesByCode = municipalityRepository.findAll().stream()
                .collect(Collectors.toMap(Municipality::istatCode, Function.identity(), (a, b) -> a));
        Map<String, Municipality> municipalitiesByName = municipalitiesByCode.values().stream()
                .collect(Collectors.toMap(
                        m -> m.name().toLowerCase(Locale.ROOT),
                        Function.identity(),
                        (a, b) -> a));
        Map<UUID, Municipality> resolved = new HashMap<>();
        for (UUID id : ids) {
            recipientRepository.findById(id)
                    .map(r -> resolveMunicipality(r, municipalitiesByCode, municipalitiesByName))
                    .ifPresent(m -> resolved.put(id, m));
        }
        return resolved;
    }

    @Override
    @Transactional
    public List<RecipientDto> findAvailableRecipients(UUID measureId, LocalDate date, LocalTime startTime, LocalTime endTime) {
        validateTimeWindow(startTime, endTime);
        LocalDateTime now = LocalDateTime.now();
        List<Recipient> active = recipientRepository.findAllActive();
        purgeAndPersistExpiredSlots(active, now);
        return active.stream()
                .filter(r -> r.matchesAvailability(measureId, Boolean.TRUE, date, startTime, endTime))
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional
    public void reserve(UUID recipientId, UUID slotId, UUID assignmentId) {
        Recipient recipient = recipientRepository.findById(recipientId)
                .orElseThrow(() -> new IllegalArgumentException("Erogatore non trovato"));
        purgeAndPersistExpiredSlots(recipient, LocalDateTime.now());
        recipient.bookAvailability(slotId, assignmentId);
        recipientRepository.save(recipient);
    }

    @Override
    @Transactional
    public void release(UUID assignmentId) {
        recipientRepository.findByBookedAssignmentId(assignmentId).ifPresent(recipient -> {
            recipient.purgeExpiredAvailabilities(LocalDateTime.now());
            recipient.releaseByAssignment(assignmentId);
            recipientRepository.save(recipient);
        });
    }

    /** Purges all expired availability slots (both free and booked) across all recipients in the database. */
    @Transactional
    public void purgeAllExpiredAvailabilities() {
        purgeAndPersistExpiredSlots(recipientRepository.findAllActive(), LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public List<MeasureDto> getCurrentOperatorOfferedMeasures() {
        Recipient recipient = loadCurrentRecipient();
        return catalogQueryService.findByIds(recipient.getOfferedMeasureIds()).stream()
                .filter(MeasureDto::active)
                .sorted(Comparator.comparing(MeasureDto::name))
                .toList();
    }

    /** US#9: misure del catalogo dichiarate dall'erogatore autenticato (vuoto se non ha un profilo erogatore). */
    @Transactional(readOnly = true)
    public Set<UUID> getCurrentOfferedMeasureIds() {
        return recipientRepository.findById(currentUserProvider.currentUserId())
                .<Set<UUID>>map(recipient -> new HashSet<>(recipient.getOfferedMeasureIds()))
                .orElseGet(HashSet::new);
    }

    /**
     * US#9: l'OPT o l'Operatore autenticato dichiara le misure del catalogo che offre (ADR-022).
     * Si possono scegliere solo misure attive; quelle già offerte ma disattivate nel catalogo non
     * compaiono nell'elenco e restano invariate. La ricerca del Banco legge le misure dal profilo,
     * quindi vede la modifica subito.
     */
    @Transactional
    public void declareCurrentOfferedMeasures(Set<UUID> measureIds) {
        Recipient recipient = loadCurrentRecipient();
        Set<UUID> selected = measureIds != null ? measureIds : Set.of();
        for (UUID measureId : selected) {
            if (measureId == null || !catalogQueryService.isActive(measureId)) {
                throw new IllegalArgumentException("Una delle misure selezionate non è più disponibile nel catalogo");
            }
        }

        Set<UUID> declared = new HashSet<>(selected);
        recipient.getOfferedMeasureIds().stream()
                .filter(measureId -> !catalogQueryService.isActive(measureId))
                .forEach(declared::add);

        // le fasce già passate non contano: si eliminano prima di controllare gli appuntamenti fissati
        recipient.purgeExpiredAvailabilities(LocalDateTime.now());
        Set<UUID> blocked = new HashSet<>(recipient.getOfferedMeasureIds());
        blocked.removeAll(declared);
        blocked.retainAll(recipient.bookedMeasureIds());
        if (!blocked.isEmpty()) {
            String names = catalogQueryService.findByIds(blocked).stream()
                    .map(MeasureDto::name)
                    .sorted()
                    .collect(Collectors.joining(", "));
            throw new IllegalStateException("Non puoi togliere " + names
                    + ": hai appuntamenti già fissati per " + (blocked.size() == 1 ? "questa misura" : "queste misure")
                    + ". Potrai toglierla quando non avrai più appuntamenti in programma");
        }

        recipient.declareOfferedMeasures(declared);
        recipientRepository.save(recipient);
        log.info("AUDIT | event=OFFERED_MEASURES_UPDATED | accountId={} | measures={}", recipient.getId(), declared.size());
    }

    @Transactional
    public List<AvailabilitySlotDto> getCurrentOperatorAvailabilities() {
        Recipient recipient = loadCurrentRecipient();
        purgeAndPersistExpiredSlots(recipient, LocalDateTime.now());
        Map<UUID, String> measureNames = resolveMeasureNames(recipient.getAvailabilities());
        return recipient.getSortedAvailabilities().stream()
                .map(slot -> toSlotDto(slot, measureNames))
                .toList();
    }

    /**
     * Registers availability slots for the currently authenticated OPT or OPERATORE,
     * bound to a specific offered measure and optionally split into fixed-duration intervals.
     */
    @Transactional
    public void registerCurrentOperatorAvailability(UUID measureId,
                                                    LocalDate singleDate,
                                                    Set<DayOfWeek> daysOfWeek,
                                                    LocalDate rangeStart,
                                                    LocalDate rangeEnd,
                                                    LocalTime startTime,
                                                    LocalTime endTime,
                                                    Integer slotDurationMinutes) {
        Recipient recipient = loadCurrentRecipient();
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        LocalTime nowTime = now.toLocalTime();

        if (measureId == null) {
            throw new IllegalArgumentException("Selezionare la misura a cui associare la disponibilità");
        }
        if (!catalogQueryService.isActive(measureId)) {
            throw new IllegalArgumentException("La misura selezionata non è più attiva");
        }
        if (startTime == null || endTime == null) {
            throw new IllegalArgumentException("L'ora di inizio e l'ora di fine sono obbligatorie");
        }
        validateTimeWindow(startTime, endTime);

        List<LocalDate> targetDates = resolveTargetDates(singleDate, daysOfWeek, rangeStart, rangeEnd, today);
        for (LocalDate targetDate : targetDates) {
            if (targetDate.isEqual(today) && startTime.isBefore(nowTime)) {
                throw new IllegalArgumentException(
                        "Non è possibile inserire disponibilità per una fascia oraria già iniziata o trascorsa"
                );
            }
        }

        List<LocalTime[]> timeSlices = splitTimeWindow(startTime, endTime, slotDurationMinutes);

        List<AvailabilitySlot> newSlots = new ArrayList<>();
        for (LocalDate date : targetDates) {
            for (LocalTime[] slice : timeSlices) {
                newSlots.add(AvailabilitySlot.create(measureId, date, slice[0], slice[1]));
            }
        }

        recipient.purgeExpiredAvailabilities(now);
        recipient.addAvailabilities(newSlots);
        recipientRepository.save(recipient);
    }

    @Transactional
    public void removeCurrentOperatorAvailability(UUID slotId) {
        Recipient recipient = loadCurrentRecipient();
        boolean purged = recipient.purgeExpiredAvailabilities(LocalDateTime.now());
        boolean stillPresent = recipient.getAvailabilities().stream()
                .anyMatch(slot -> slot.id().equals(slotId));
        if (stillPresent) {
            recipient.removeAvailability(slotId);
            recipientRepository.save(recipient);
        } else if (purged) {
            recipientRepository.save(recipient);
        } else {
            throw new IllegalArgumentException("Fascia di disponibilità non trovata");
        }
    }

    /**
     * Searches active OPT and Operatori for the Banco combining measure, text, availability,
     * and optional territorial distance/radius filters (US#15, US#16, US#18, ADR-019).
     */
    @Transactional
    public List<RecipientView> search(ErogatoriFilter filter) {
        if (currentUserProvider.currentRole() != Role.BANCO) {
            throw new AccessDeniedException("Accesso consentito solo al profilo BANCO");
        }

        ErogatoriFilter criteria = (filter != null) ? filter : ErogatoriFilter.empty();
        validateTimeWindow(criteria.startTime(), criteria.endTime());

        String normalizedRefCode = (criteria.referenceMunicipalityCode() != null
                && !criteria.referenceMunicipalityCode().isBlank())
                ? criteria.referenceMunicipalityCode().trim()
                : null;

        Double radiusKm = criteria.radiusKm();
        if (radiusKm != null) {
            if (!Double.isFinite(radiusKm) || radiusKm < 0.0) {
                throw new IllegalArgumentException("Il raggio in km non può essere negativo");
            }
            if (normalizedRefCode == null) {
                throw new IllegalArgumentException("Selezionare un comune di riferimento per applicare il filtro sul raggio");
            }
        }

        Municipality referenceMunicipality = null;
        Map<String, Municipality> municipalitiesByCode = Map.of();
        Map<String, Municipality> municipalitiesByName = Map.of();
        if (normalizedRefCode != null) {
            referenceMunicipality = municipalityRepository.findByIstatCode(normalizedRefCode)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Comune di riferimento non valido: " + normalizedRefCode));
            municipalitiesByCode = municipalityRepository.findAll().stream()
                    .collect(Collectors.toMap(Municipality::istatCode, Function.identity(), (a, b) -> a));
            municipalitiesByName = municipalitiesByCode.values().stream()
                    .collect(Collectors.toMap(
                            m -> m.name().toLowerCase(Locale.ROOT),
                            Function.identity(),
                            (a, b) -> a));
        }

        UUID measureId = criteria.measureId();
        if (measureId != null && !catalogQueryService.isActive(measureId)) {
            return List.of();
        }

        List<Recipient> baseList = (measureId != null)
                ? recipientRepository.findActiveByOfferedMeasureId(measureId)
                : recipientRepository.findAllActive();

        purgeAndPersistExpiredSlots(baseList, LocalDateTime.now());

        String query = (criteria.q() != null) ? criteria.q().trim().toLowerCase() : "";

        List<Recipient> filtered = baseList.stream()
                .filter(r -> query.isEmpty()
                        || r.getName().toLowerCase().contains(query)
                        || r.getCity().toLowerCase().contains(query))
                .filter(r -> r.matchesAvailability(
                        measureId,
                        criteria.requiredAvailable(),
                        criteria.date(),
                        criteria.startTime(),
                        criteria.endTime()))
                .toList();

        if (referenceMunicipality == null) {
            return filtered.stream()
                    .map(r -> toView(r, null))
                    .toList();
        }

        final Municipality ref = referenceMunicipality;
        final Map<String, Municipality> lookupByCode = municipalitiesByCode;
        final Map<String, Municipality> lookupByName = municipalitiesByName;

        List<RecipientView> viewsWithDistance = new ArrayList<>();
        for (Recipient recipient : filtered) {
            Double distanceKm = computeDistanceKm(ref, recipient, lookupByCode, lookupByName);
            if (radiusKm != null && (distanceKm == null || distanceKm > radiusKm)) {
                continue;
            }
            viewsWithDistance.add(toView(recipient, distanceKm));
        }

        viewsWithDistance.sort(Comparator
                .comparing(RecipientView::distanceKm, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(RecipientView::name, String.CASE_INSENSITIVE_ORDER));
        return viewsWithDistance;
    }

    /**
     * Builds the monthly calendar breakdown for a single OPT or Operatore requested by the Banco.
     */
    @Transactional
    public RecipientCalendarView getRecipientCalendarMonth(UUID recipientId, Integer year, Integer month) {
        if (currentUserProvider.currentRole() != Role.BANCO) {
            throw new AccessDeniedException("Accesso consentito solo al profilo BANCO");
        }

        Recipient recipient = recipientRepository.findById(recipientId)
                .filter(Recipient::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Erogatore non trovato o non attivo"));

        purgeAndPersistExpiredSlots(recipient, LocalDateTime.now());

        List<AvailabilitySlot> sortedSlots = recipient.getSortedAvailabilities();
        YearMonth targetMonth = resolveTargetMonth(year, month, sortedSlots);

        Map<UUID, String> measureNames = resolveMeasureNames(recipient.getAvailabilities());
        Map<LocalDate, List<AvailabilitySlot>> slotsByDate = sortedSlots.stream()
                .filter(s -> YearMonth.from(s.date()).equals(targetMonth))
                .collect(Collectors.groupingBy(AvailabilitySlot::date));

        List<RecipientCalendarView.CalendarDayView> dayViews = new ArrayList<>();
        for (int day = 1; day <= targetMonth.lengthOfMonth(); day++) {
            LocalDate currentDate = targetMonth.atDay(day);
            List<AvailabilitySlot> daySlots = slotsByDate.getOrDefault(currentDate, List.of());

            String status;
            if (daySlots.isEmpty()) {
                status = "GRAY";
            } else if (daySlots.stream().anyMatch(slot -> !slot.booked())) {
                status = "GREEN";
            } else {
                status = "RED";
            }

            List<RecipientCalendarView.CalendarSlotView> slotViews = daySlots.stream()
                    .map(s -> new RecipientCalendarView.CalendarSlotView(
                            s.id(),
                            measureNames.getOrDefault(s.measureId(), "Misura"),
                            s.startTime().format(TIME_FMT),
                            s.endTime().format(TIME_FMT),
                            s.booked()
                    ))
                    .toList();

            dayViews.add(new RecipientCalendarView.CalendarDayView(
                    day,
                    currentDate.toString(),
                    currentDate.format(DATE_FMT),
                    status,
                    slotViews
            ));
        }

        YearMonth prev = targetMonth.minusMonths(1);
        YearMonth next = targetMonth.plusMonths(1);
        String monthName = targetMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.ITALIAN);
        String monthLabel = monthName.substring(0, 1).toUpperCase(Locale.ITALIAN)
                + monthName.substring(1) + " " + targetMonth.getYear();

        int leadingEmptyCells = targetMonth.atDay(1).getDayOfWeek().getValue() - 1; // Monday = 0 .. Sunday = 6

        return new RecipientCalendarView(
                recipient.getId(),
                recipient.getName(),
                OperatorCategory.labelFor(recipient.getType(), recipient.getOperatorCategory(), recipient.getName()),
                targetMonth.getYear(),
                targetMonth.getMonthValue(),
                monthLabel,
                prev.getYear(),
                prev.getMonthValue(),
                next.getYear(),
                next.getMonthValue(),
                leadingEmptyCells,
                dayViews
        );
    }

    @Transactional(readOnly = true)
    public List<MeasureDto> selectableMeasures() {
        return catalogQueryService.findActiveMeasures();
    }

    /** Reference municipalities available for the territorial filter drop-down (ADR-019). */
    @Transactional(readOnly = true)
    public List<Municipality> selectableMunicipalities() {
        return municipalityRepository.findAll();
    }

    private void purgeAndPersistExpiredSlots(Recipient recipient, LocalDateTime now) {
        if (recipient.purgeExpiredAvailabilities(now)) {
            recipientRepository.save(recipient);
        }
    }

    private void purgeAndPersistExpiredSlots(List<Recipient> recipients, LocalDateTime now) {
        for (Recipient recipient : recipients) {
            purgeAndPersistExpiredSlots(recipient, now);
        }
    }

    private Municipality resolveMunicipality(Recipient recipient,
                                             Map<String, Municipality> municipalitiesByCode,
                                             Map<String, Municipality> municipalitiesByName) {
        String code = recipient.getMunicipalityCode();
        if (code != null && !code.isBlank()) {
            Municipality byCode = municipalitiesByCode.get(code.trim());
            if (byCode != null) {
                return byCode;
            }
        }
        String city = recipient.getCity();
        if (city != null && !city.isBlank()) {
            return municipalitiesByName.get(city.trim().toLowerCase(Locale.ROOT));
        }
        return null;
    }

    private Double computeDistanceKm(Municipality reference,
                                     Recipient recipient,
                                     Map<String, Municipality> municipalitiesByCode,
                                     Map<String, Municipality> municipalitiesByName) {
        String recipientMunicipalityCode = recipient.getMunicipalityCode();
        if (recipientMunicipalityCode != null && !recipientMunicipalityCode.isBlank()) {
            String code = recipientMunicipalityCode.trim();
            if (reference.istatCode().equals(code)) {
                return 0.0;
            }
            Municipality target = municipalitiesByCode.get(code);
            if (target != null) {
                return GeoDistance.haversineKm(
                        reference.latitude(),
                        reference.longitude(),
                        target.latitude(),
                        target.longitude()
                );
            }
        }

        String city = recipient.getCity();
        if (city != null && !city.isBlank()) {
            Municipality byName = municipalitiesByName.get(city.trim().toLowerCase(Locale.ROOT));
            if (byName != null) {
                if (reference.istatCode().equals(byName.istatCode())) {
                    return 0.0;
                }
                return GeoDistance.haversineKm(
                        reference.latitude(),
                        reference.longitude(),
                        byName.latitude(),
                        byName.longitude()
                );
            }
        }
        return null;
    }

    private YearMonth resolveTargetMonth(Integer year, Integer month, List<AvailabilitySlot> sortedSlots) {
        if (year != null && month != null && month >= 1 && month <= 12) {
            return YearMonth.of(year, month);
        }
        LocalDate today = LocalDate.now();
        return sortedSlots.stream()
                .map(AvailabilitySlot::date)
                .filter(d -> !d.isBefore(today))
                .findFirst()
                .map(YearMonth::from)
                .orElseGet(() -> sortedSlots.isEmpty()
                        ? YearMonth.from(today)
                        : YearMonth.from(sortedSlots.get(0).date()));
    }

    private List<LocalTime[]> splitTimeWindow(LocalTime startTime, LocalTime endTime, Integer slotDurationMinutes) {
        if (slotDurationMinutes == null) {
            return List.<LocalTime[]>of(new LocalTime[]{startTime, endTime});
        }
        if (slotDurationMinutes <= 0) {
            throw new IllegalArgumentException("La durata dell'intervallamento deve essere positiva");
        }
        long totalMinutes = ChronoUnit.MINUTES.between(startTime, endTime);
        if (totalMinutes < slotDurationMinutes) {
            throw new IllegalArgumentException(String.format(
                    "La fascia oraria selezionata (%d min) è inferiore alla durata del singolo slot (%d min)",
                    totalMinutes, slotDurationMinutes
            ));
        }
        if (totalMinutes % slotDurationMinutes != 0) {
            throw new IllegalArgumentException(String.format(
                    "L'intervallo %s - %s (%d min) non è divisibile esattamente in slot da %d minuti",
                    startTime.format(TIME_FMT), endTime.format(TIME_FMT), totalMinutes, slotDurationMinutes
            ));
        }

        List<LocalTime[]> slices = new ArrayList<>();
        LocalTime cursor = startTime;
        while (cursor.isBefore(endTime)) {
            LocalTime next = cursor.plusMinutes(slotDurationMinutes);
            slices.add(new LocalTime[]{cursor, next});
            cursor = next;
        }
        return slices;
    }

    private Recipient loadCurrentRecipient() {
        Role role = currentUserProvider.currentRole();
        if (role != Role.OPERATORE && role != Role.OPT) {
            throw new AccessDeniedException("Accesso consentito solo ai profili OPT e OPERATORE");
        }
        UUID userId = currentUserProvider.currentUserId();
        Recipient recipient = recipientRepository.findById(userId)
                .orElseThrow(() -> new AccessDeniedException("Profilo erogatore non trovato"));
        if ((recipient.getType() != RecipientType.OPERATORE && recipient.getType() != RecipientType.OPT)
                || !recipient.isActive()) {
            throw new AccessDeniedException("Erogatore non attivo o non autorizzato");
        }
        return recipient;
    }

    private List<LocalDate> resolveTargetDates(LocalDate singleDate,
                                               Set<DayOfWeek> daysOfWeek,
                                               LocalDate rangeStart,
                                               LocalDate rangeEnd,
                                               LocalDate today) {
        boolean weekdaysSelected = daysOfWeek != null && !daysOfWeek.isEmpty();
        boolean periodGiven = rangeStart != null || rangeEnd != null;

        // #74: single date and weekdays are alternative modes, never mixed silently
        if (singleDate != null && (weekdaysSelected || periodGiven)) {
            throw new IllegalArgumentException(
                    "Selezionare una data specifica oppure i giorni della settimana con il periodo, non entrambi");
        }
        // #74: a period without weekdays gets its own message, not the single-date one
        if (!weekdaysSelected && periodGiven) {
            throw new IllegalArgumentException(
                    "Selezionare almeno un giorno della settimana per il periodo indicato");
        }

        if (daysOfWeek != null && !daysOfWeek.isEmpty()) {
            if (rangeStart == null || rangeEnd == null) {
                throw new IllegalArgumentException(
                        "Specificare la data di inizio e fine periodo per i giorni della settimana selezionati");
            }
            if (rangeStart.isBefore(today)) {
                throw new IllegalArgumentException(
                        "La data di inizio periodo non può essere precedente alla data odierna");
            }
            if (rangeEnd.isBefore(rangeStart)) {
                throw new IllegalArgumentException(
                        "La data di fine periodo deve essere successiva o uguale alla data di inizio");
            }
            if (ChronoUnit.DAYS.between(rangeStart, rangeEnd) > MAX_RANGE_DAYS) {
                throw new IllegalArgumentException(
                        "L'intervallo per i giorni della settimana non può superare 90 giorni");
            }
            List<LocalDate> dates = new ArrayList<>();
            for (LocalDate d = rangeStart; !d.isAfter(rangeEnd); d = d.plusDays(1)) {
                if (daysOfWeek.contains(d.getDayOfWeek())) {
                    dates.add(d);
                }
            }
            if (dates.isEmpty()) {
                throw new IllegalArgumentException(
                        "Nessuna data corrisponde ai giorni della settimana selezionati nell'intervallo indicato");
            }
            return dates;
        }

        if (singleDate == null) {
            throw new IllegalArgumentException("Selezionare una data specifica oppure uno o più giorni della settimana");
        }
        if (singleDate.isBefore(today)) {
            throw new IllegalArgumentException("Non è possibile inserire disponibilità in date passate");
        }
        return List.of(singleDate);
    }

    private void validateTimeWindow(LocalTime startTime, LocalTime endTime) {
        if (startTime != null && (startTime.getMinute() % 15 != 0 || startTime.getSecond() != 0)) {
            throw new IllegalArgumentException(
                    "Gli orari devono essere cadenzati a intervalli di 15 minuti (es. 15:00, 15:15, 15:30, 15:45)"
            );
        }
        if (endTime != null && (endTime.getMinute() % 15 != 0 || endTime.getSecond() != 0)) {
            throw new IllegalArgumentException(
                    "Gli orari devono essere cadenzati a intervalli di 15 minuti (es. 15:00, 15:15, 15:30, 15:45)"
            );
        }
        if (startTime != null && endTime != null && !endTime.isAfter(startTime)) {
            throw new IllegalArgumentException("L'ora di fine deve essere successiva all'ora di inizio");
        }
    }

    private Map<UUID, String> resolveMeasureNames(Set<AvailabilitySlot> slots) {
        Set<UUID> measureIds = slots.stream()
                .map(AvailabilitySlot::measureId)
                .collect(Collectors.toSet());
        if (measureIds.isEmpty()) {
            return Map.of();
        }
        return catalogQueryService.findByIds(measureIds).stream()
                .collect(Collectors.toMap(MeasureDto::id, MeasureDto::name, (a, b) -> a));
    }

    private RecipientDto toDto(Recipient recipient) {
        return new RecipientDto(
                recipient.getId(),
                recipient.getName(),
                recipient.getType(),
                recipient.getOperatorCategory());
    }

    private AvailabilitySlotDto toSlotDto(AvailabilitySlot slot, Map<UUID, String> measureNames) {
        return new AvailabilitySlotDto(
                slot.id(),
                slot.measureId(),
                measureNames.getOrDefault(slot.measureId(), "Misura"),
                slot.date(),
                slot.startTime(),
                slot.endTime(),
                slot.booked()
        );
    }

    private RecipientView toView(Recipient recipient, Double distanceKm) {
        List<String> measureNames = catalogQueryService.findByIds(recipient.getOfferedMeasureIds()).stream()
                .filter(MeasureDto::active)
                .map(MeasureDto::name)
                .sorted()
                .toList();

        List<String> availabilitySummaries = recipient.getSortedAvailabilities().stream()
                .map(slot -> slot.date().format(DATE_FMT) + " · "
                        + slot.startTime().format(TIME_FMT) + " - " + slot.endTime().format(TIME_FMT))
                .toList();

        return new RecipientView(
                recipient.getId(),
                recipient.getName(),
                recipient.getType(),
                recipient.getCity(),
                recipient.getContactEmail(),
                recipient.getPhone(),
                measureNames,
                availabilitySummaries,
                recipient.isAvailableForNewRequests(),
                recipient.availabilityStatusLabel(),
                distanceKm
        );
    }
}