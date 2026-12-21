package it.unina.picus.requests.application;

import it.unina.picus.audit.api.AuditEvent;
import it.unina.picus.audit.api.AuditLog;
import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.AvailabilityReservationService;
import it.unina.picus.organizations.api.AvailabilitySlotDto;
import it.unina.picus.organizations.api.GeoPointDto;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.requests.api.PendingAssignmentNotificationDto;
import it.unina.picus.requests.api.PendingRequestNotificationDto;
import it.unina.picus.requests.api.RequestNotificationQueryService;
import it.unina.picus.requests.api.RequestUpdateNotificationDto;
import it.unina.picus.requests.domain.AppointmentDetails;
import it.unina.picus.requests.domain.AppointmentModality;
import it.unina.picus.requests.domain.Assignment;
import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.RequestStatus;
import it.unina.picus.requests.domain.ServiceRequest;
import it.unina.picus.requests.domain.ServiceRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RequestService implements RequestNotificationQueryService {

    private static final Logger log = LoggerFactory.getLogger(RequestService.class);

    /** Come in CommunicationService: date salvate in Instant e mostrate in Europe/Rome. */
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Europe/Rome");

    private static final String UNKNOWN_RECIPIENT = "Ente non disponibile";
    private static final long DEFAULT_ASSIGNMENT_TIMEOUT_HOURS = 72L;

    private final ServiceRequestRepository requests;
    private final CatalogQueryService catalog;
    private final RecipientQueryService recipients;
    private final CurrentUserProvider currentUser;
    private final AvailabilityReservationService reservations;
    private final Duration assignmentTimeout;
    private final Clock clock;
    /** ADR-029, QS#28: registro degli accessi negati e avviso dopo tentativi ripetuti. */
    private final AuditLog auditLog;

    @Autowired
    public RequestService(ServiceRequestRepository requests,
                          CatalogQueryService catalog,
                          RecipientQueryService recipients,
                          CurrentUserProvider currentUser,
                          AvailabilityReservationService reservations,
                          @Value("${picus.requests.assignment-timeout-hours:72}") long assignmentTimeoutHours,
                          AuditLog auditLog) {
        this(requests, catalog, recipients, currentUser, reservations,
                Duration.ofHours(assignmentTimeoutHours), Clock.system(DISPLAY_ZONE), auditLog);
    }

    /** Senza registro di audit: usato dai test unitari che costruiscono il servizio a mano. */
    public RequestService(ServiceRequestRepository requests,
                          CatalogQueryService catalog,
                          RecipientQueryService recipients,
                          CurrentUserProvider currentUser,
                          AvailabilityReservationService reservations) {
        this(requests, catalog, recipients, currentUser, reservations,
                Duration.ofHours(DEFAULT_ASSIGNMENT_TIMEOUT_HOURS), Clock.system(DISPLAY_ZONE));
    }

    /** Senza registro di audit: per i test unitari sul timeout delle proposte (ADR-035). */
    RequestService(ServiceRequestRepository requests,
                   CatalogQueryService catalog,
                   RecipientQueryService recipients,
                   CurrentUserProvider currentUser,
                   AvailabilityReservationService reservations,
                   Duration assignmentTimeout,
                   Clock clock) {
        this(requests, catalog, recipients, currentUser, reservations, assignmentTimeout, clock, event -> { });
    }

    RequestService(ServiceRequestRepository requests,
                   CatalogQueryService catalog,
                   RecipientQueryService recipients,
                   CurrentUserProvider currentUser,
                   AvailabilityReservationService reservations,
                   Duration assignmentTimeout,
                   Clock clock,
                   AuditLog auditLog) {
        this.auditLog = Objects.requireNonNull(auditLog, "AuditLog obbligatorio");
        this.requests = requests;
        this.catalog = catalog;
        this.recipients = recipients;
        this.currentUser = currentUser;
        this.reservations = Objects.requireNonNull(reservations, "AvailabilityReservationService obbligatorio");
        if (assignmentTimeout == null || assignmentTimeout.isNegative() || assignmentTimeout.isZero()) {
            throw new IllegalArgumentException("Il timeout dell'incarico deve essere positivo");
        }
        this.assignmentTimeout = assignmentTimeout;
        this.clock = Objects.requireNonNull(clock, "Clock obbligatorio");
    }

    /** Misure attive selezionabili nel form di US#11 (AC1, ADR-016). */
    @Transactional(readOnly = true)
    public List<MeasureDto> selectableMeasures() {
        return catalog.findActiveMeasures();
    }

    /**
     * US#11: la OPT richiedente invia una richiesta per una misura attiva del catalogo,
     * registrando solo i dati minimi consentiti da ADR-016.
     */
    @Transactional
    public UUID submitRequest(UUID measureId, BeneficiaryType beneficiaryType, Integer householdSize) {
        return submitRequest(measureId, beneficiaryType, householdSize, null);
    }

    /**
     * US#11: la OPT richiedente invia una richiesta per una misura attiva del catalogo
     * con eventuali dettagli facoltativi di supporto.
     */
    @Transactional
    public UUID submitRequest(UUID measureId,
                              BeneficiaryType beneficiaryType,
                              Integer householdSize,
                              String details) {
        if (measureId == null || !catalog.isActive(measureId)) {
            throw new IllegalArgumentException("La misura selezionata non è attiva o non esiste");
        }
        UUID me = currentUser.currentUserId();
        ServiceRequest request = ServiceRequest.submit(
                me, measureId, beneficiaryType, householdSize, details, Instant.now());
        requests.save(request);
        return request.getId();
    }

    /**
     * US#27 & ADR-018: restituisce lo stato aggiornato delle richieste dell'OPT corrente
     * e aggiorna requesterSeenAt in modo idempotente (schema markRead di ADR-009).
     */
    @Transactional
    public List<RequesterRequestView> getRequestsForCurrentOpt() {
        return buildRequesterViews(currentUser.currentUserId(), true);
    }

    /**
     * Requests updated since the OPT's last visit, without marking them seen:
     * the source of the navbar notifications menu (the badge count stays in
     * {@link #countUnseenRequestsForCurrentOpt()}).
     */
    @Transactional(readOnly = true)
    public List<RequesterRequestView> listUnseenUpdatesForCurrentOpt() {
        return buildRequesterViews(currentUser.currentUserId(), false).stream()
                .filter(RequesterRequestView::updatedSinceLastVisit)
                .toList();
    }

    /** Contratto {@code requests.api} per il menu notifiche (ADR-003): stessa sorgente di {@link #listUnseenUpdatesForCurrentOpt()}. */
    @Override
    @Transactional(readOnly = true)
    public List<RequestUpdateNotificationDto> unseenUpdatesForCurrentOpt() {
        return listUnseenUpdatesForCurrentOpt().stream()
                .map(v -> new RequestUpdateNotificationDto(v.measureName(), v.lastStatusChangeAt()))
                .toList();
    }

    private List<RequesterRequestView> buildRequesterViews(UUID me, boolean markSeen) {
        List<ServiceRequest> myRequests = requests.findByRequesterIdOrderByCreatedAtDesc(me);
        if (myRequests.isEmpty()) {
            return List.of();
        }

        Set<UUID> measureIds = myRequests.stream().map(ServiceRequest::getMeasureId)
                .collect(Collectors.toCollection(HashSet::new));
        // US#92: anche le misure suggerite dagli erogatori con l'esito
        myRequests.forEach(r -> r.completedAssignment()
                .map(Assignment::getSuggestedMeasureId)
                .ifPresent(measureIds::add));
        Map<UUID, String> measureNames = batchMeasureNames(measureIds);
        // Telefono dell'erogatore dell'appuntamento (programmato o completato), senza il suo nome (ADR-017).
        Set<UUID> providerIds = myRequests.stream()
                .flatMap(r -> r.getAssignments().stream())
                .filter(a -> a.getStatus() == AssignmentStatus.ACCETTATO
                        || a.getStatus() == AssignmentStatus.EROGATA
                        || a.getStatus() == AssignmentStatus.NON_EROGATA)
                .map(Assignment::getProviderId)
                .collect(Collectors.toCollection(HashSet::new));
        Map<UUID, String> providerPhones = providerIds.isEmpty() ? Map.of() : recipients.findPhonesByIds(providerIds);

        Instant now = Instant.now();
        List<RequesterRequestView> views = new ArrayList<>(myRequests.size());
        for (ServiceRequest request : myRequests) {
            boolean unseen = request.hasUnseenUpdate();
            Assignment completed = request.completedAssignment().orElse(null);
            Assignment accepted = request.getAssignments().stream()
                    .filter(a -> a.getStatus() == AssignmentStatus.ACCETTATO)
                    .findFirst().orElse(null);
            Assignment relevant = completed != null ? completed : accepted;
            UUID suggestedMeasureId = completed != null ? completed.getSuggestedMeasureId() : null;
            views.add(new RequesterRequestView(
                    request.getId(),
                    measureNames.getOrDefault(request.getMeasureId(), "Misura non disponibile"),
                    request.getBeneficiaryType(),
                    request.getHouseholdSize(),
                    request.getStatus(),
                    toDisplay(request.getCreatedAt()),
                    toDisplay(request.getLastStatusChangeAt()),
                    unseen,
                    request.getRejectionReason(),
                    AppointmentView.from(request.acceptedAppointment().orElse(null)),
                    request.getDetails(),
                    request.isAwaitingReassignmentAfterRenounce(),
                    completed != null ? completed.getStatus() : null,
                    completed != null ? completed.getProviderReason() : null,
                    suggestedMeasureId,
                    suggestedMeasureId != null ? measureNames.get(suggestedMeasureId) : null,
                    relevant != null ? providerPhones.get(relevant.getProviderId()) : null
            ));
            if (markSeen && request.markSeenByRequester(now)) {
                requests.save(request);
            }
        }
        return views;
    }

    /** Badge ADR-018 per la OPT richiedente: richieste aggiornate dall'ultima visita. */
    @Transactional(readOnly = true)
    public long countUnseenRequestsForCurrentOpt() {
        return requests.countUnseenByRequesterId(currentUser.currentUserId());
    }

    /** Badge ADR-018 per l'erogatore (OPT o Operatore): incarichi in stato PROPOSTO. */
    @Transactional(readOnly = true)
    public long countPendingAssignmentsForCurrentProvider() {
        return requests.countAssignmentsByProviderIdAndStatus(currentUser.currentUserId(), AssignmentStatus.PROPOSTO);
    }

    /**
     * Coda dell'erogatore (ADR-017, ADR-018): restituisce solo gli incarichi indirizzati
     * all'utente corrente, con gli incarichi PROPOSTO in evidenza e ordinati dal più recente.
     */
    @Transactional(readOnly = true)
    public List<ProviderAssignmentView> getAssignmentsForCurrentProvider() {
        UUID me = currentUser.currentUserId();
        List<ServiceRequest> relatedRequests = requests.findByProviderIdOrderByCreatedAtDesc(me);
        if (relatedRequests.isEmpty()) {
            return List.of();
        }

        Set<UUID> measureIds = relatedRequests.stream().map(ServiceRequest::getMeasureId)
                .collect(Collectors.toCollection(HashSet::new));
        // US#92: anche le misure suggerite con l'esito
        relatedRequests.forEach(r -> r.getAssignments().stream()
                .map(Assignment::getSuggestedMeasureId)
                .filter(Objects::nonNull)
                .forEach(measureIds::add));
        Map<UUID, String> measureNames = batchMeasureNames(measureIds);
        Map<UUID, String> requesterCities = recipients.findCitiesByIds(
                relatedRequests.stream().map(ServiceRequest::getRequesterId).collect(Collectors.toSet()));
        List<AvailabilitySlotDto> providerSlots = recipients.findAvailabilitiesByOperatorId(me);
        LocalDate today = LocalDate.now(DISPLAY_ZONE);
        Instant now = Instant.now();

        List<ProviderAssignmentView> views = new ArrayList<>();
        for (ServiceRequest request : relatedRequests) {
            String measureName = measureNames.getOrDefault(request.getMeasureId(), "Misura non disponibile");
            String city = requesterCities.getOrDefault(request.getRequesterId(), "Comune non disponibile");
            for (Assignment assignment : request.getAssignments()) {
                if (assignment.getProviderId().equals(me)) {
                    List<SlotOptionView> availableSlots = assignment.getStatus() == AssignmentStatus.PROPOSTO
                            ? eligibleSlots(providerSlots, request.getMeasureId(), today).stream()
                                    .map(s -> new SlotOptionView(s.id(), s.date(), s.startTime(), s.endTime()))
                                    .toList()
                            : List.of();
                    views.add(new ProviderAssignmentView(
                            assignment.getId(),
                            measureName,
                            city,
                            request.getBeneficiaryType(),
                            request.getHouseholdSize(),
                            assignment.getStatus(),
                            toDisplay(assignment.getProposedAt()),
                            toDisplay(assignment.getRespondedAt()),
                            AppointmentView.from(assignment.getAppointment()),
                            availableSlots,
                            request.getDetails(),
                            assignment.isRenounceableAt(now, DISPLAY_ZONE),
                            assignment.getProviderReason(),
                            assignment.isOutcomeRecordableAt(now, DISPLAY_ZONE),
                            assignment.isAwaitingOutcomeAt(now, DISPLAY_ZONE),
                            assignment.getSuggestedMeasureId() != null
                                    ? measureNames.get(assignment.getSuggestedMeasureId())
                                    : null
                    ));
                }
            }
        }

        views.sort(Comparator
                .comparing((ProviderAssignmentView v) -> v.status() != AssignmentStatus.PROPOSTO)
                .thenComparing(ProviderAssignmentView::proposedAt, Comparator.reverseOrder()));
        return views;
    }

    /**
     * Verifica preliminare di proprietà per le rotte POST con validazione form (ADR-012, ADR-021):
     * impedisce di restituire errori di validazione (200) su un incarico altrui o inesistente.
     */
    @Transactional(readOnly = true)
    public void assertAssignmentAccessible(String rawAssignmentId) {
        UUID assignmentId = parseUuidOrThrowNotFound(rawAssignmentId);
        loadOwnedRequest(assignmentId);
    }

    /** US#21: accetta un incarico assegnato dal Banco prenotando lo slot selezionato (ADR-015, ADR-020). */
    @Transactional
    public void acceptAssignment(String rawAssignmentId,
                                 String rawSlotId,
                                 AppointmentModality modality,
                                 String location,
                                 String contactPerson,
                                 String videoCallLink) {
        UUID assignmentId = parseUuidOrThrowNotFound(rawAssignmentId);
        ServiceRequest request = loadOwnedRequest(assignmentId);

        UUID slotId = parseSlotUuid(rawSlotId);
        UUID me = currentUser.currentUserId();
        LocalDate today = LocalDate.now(DISPLAY_ZONE);

        AvailabilitySlotDto chosenSlot = eligibleSlots(
                recipients.findAvailabilitiesByOperatorId(me), request.getMeasureId(), today)
                .stream()
                .filter(s -> s.id().equals(slotId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Lo slot selezionato non è disponibile"));

        AppointmentDetails details = new AppointmentDetails(
                chosenSlot.date(),
                chosenSlot.startTime(),
                chosenSlot.endTime(),
                modality,
                location,
                contactPerson,
                videoCallLink
        );

        Instant now = clock.instant();
        ensureNotExpired(request, assignmentId, now);
        request.acceptAssignment(assignmentId, details, now);
        reservations.reserve(me, slotId, assignmentId);
        requests.save(request);
    }

    /** US#21: accetta un incarico usando modalità e recapiti di un {@link AppointmentDetails}, con data/orario dello slot. */
    @Transactional
    public void acceptAssignment(String rawAssignmentId, String rawSlotId, AppointmentDetails details) {
        Objects.requireNonNull(details, "I dettagli dell'appuntamento sono obbligatori");
        acceptAssignment(
                rawAssignmentId,
                rawSlotId,
                details.modality(),
                details.location(),
                details.contactPerson(),
                details.videoCallLink()
        );
    }

    private static UUID parseSlotUuid(String rawSlotId) {
        if (rawSlotId == null || rawSlotId.isBlank()) {
            throw new IllegalArgumentException("Lo slot selezionato non è disponibile");
        }
        try {
            return UUID.fromString(rawSlotId.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Lo slot selezionato non è disponibile");
        }
    }

    private static List<AvailabilitySlotDto> eligibleSlots(List<AvailabilitySlotDto> slots,
                                                           UUID measureId,
                                                           LocalDate today) {
        return slots.stream()
                .filter(slot -> !slot.booked())
                .filter(slot -> Objects.equals(measureId, slot.measureId()))
                .filter(slot -> slot.date() != null && !slot.date().isBefore(today))
                .toList();
    }

    /** US#68: rifiuta un incarico assegnato dal Banco con motivazione obbligatoria (string id dall'URL, ADR-012). */
    @Transactional
    public void declineAssignment(String rawAssignmentId, String reason) {
        UUID assignmentId = parseUuidOrThrowNotFound(rawAssignmentId);
        declineAssignment(assignmentId, reason);
    }

    /** US#68: rifiuta l'incarico lasciando la richiesta IN_ATTESA (ADR-017); la motivazione resta visibile al Banco. */
    @Transactional
    public void declineAssignment(UUID assignmentId, String reason) {
        ServiceRequest request = loadOwnedRequest(assignmentId);
        Instant now = clock.instant();
        ensureNotExpired(request, assignmentId, now);
        request.declineAssignment(assignmentId, reason, now);
        requests.save(request);
    }

    /**
     * US#90, ADR-032: l'erogatore rinuncia a un incarico già accettato prima dell'inizio dell'appuntamento,
     * con motivazione obbligatoria. Lo slot prenotato viene liberato (ADR-020) e la richiesta torna IN_ATTESA,
     * pronta per essere riassegnata dal Banco (US#93).
     * Un incarico altrui o inesistente dà 404 con log WARN o INFO (ADR-012, ADR-021, QS#28).
     */
    @Transactional
    public void renounceAssignment(String rawAssignmentId, String reason) {
        UUID assignmentId = parseUuidOrThrowNotFound(rawAssignmentId);
        ServiceRequest request = loadOwnedRequest(assignmentId);
        request.renounceAssignment(assignmentId, reason, Instant.now(), DISPLAY_ZONE);
        reservations.release(assignmentId);
        requests.save(request);
    }

    /**
     * US#92, ADR-032: dopo la fine dell'appuntamento l'erogatore registra l'esito dell'incarico accettato
     * ({@code EROGATA} o {@code NON_EROGATA}, con motivazione se non erogata) ed eventualmente una misura
     * attiva del catalogo come passo successivo. La richiesta diventa COMPLETATA e la OPT richiedente
     * la vede tra le richieste aggiornate (badge ADR-018).
     * Un incarico altrui o inesistente dà 404 con log WARN o INFO (ADR-012, ADR-021, QS#28).
     */
    @Transactional
    public void recordOutcome(String rawAssignmentId,
                              AssignmentStatus outcome,
                              String reason,
                              UUID suggestedMeasureId) {
        UUID assignmentId = parseUuidOrThrowNotFound(rawAssignmentId);
        ServiceRequest request = loadOwnedRequest(assignmentId);
        if (suggestedMeasureId != null && !catalog.isActive(suggestedMeasureId)) {
            throw new IllegalArgumentException("La misura suggerita non è attiva nel catalogo");
        }
        request.recordOutcome(assignmentId, outcome, reason, suggestedMeasureId, Instant.now(), DISPLAY_ZONE);
        requests.save(request);
    }

    // --- Banco: US#35 elenco e dettaglio delle richieste ricevute ---

    /**
     * US#35: richieste ricevute dal Banco, dalla più recente.
     * Con {@code requesterId} mostra solo quelle di una OPT; un id sconosciuto dà un elenco vuoto.
     * Nomi, comuni e misure si leggono in blocco, una chiamata per modulo (ADR-016).
     */
    @Transactional(readOnly = true)
    public List<BancoRequestSummaryView> getRequestsForBanco(UUID requesterId) {
        requireBanco();
        List<ServiceRequest> found = requesterId == null
                ? requests.findAllOrderByCreatedAtDesc()
                : requests.findByRequesterIdOrderByCreatedAtDesc(requesterId);
        if (found.isEmpty()) {
            return List.of();
        }

        Set<UUID> requesterIds = found.stream().map(ServiceRequest::getRequesterId).collect(Collectors.toSet());
        Map<UUID, String> names = batchRecipientNames(requesterIds);
        Map<UUID, String> cities = recipients.findCitiesByIds(requesterIds);
        Map<UUID, String> phones = recipients.findPhonesByIds(requesterIds);
        Map<UUID, String> measureNames = batchMeasureNames(
                found.stream().map(ServiceRequest::getMeasureId).collect(Collectors.toSet()));

        return found.stream()
                .map(request -> toBancoSummary(request, names, cities, phones, measureNames))
                .toList();
    }

    /**
     * US#35: dettaglio di una richiesta con lo storico degli incarichi (ADR-017).
     * Il Banco non ha filtro di proprietà (ADR-021): un id malformato o inesistente dà 404, con log INFO.
     */
    @Transactional(readOnly = true)
    public BancoRequestDetailView getRequestDetailForBanco(String rawRequestId) {
        requireBanco();
        ServiceRequest request = loadRequestForBanco(rawRequestId);

        Set<UUID> recipientIds = new HashSet<>();
        recipientIds.add(request.getRequesterId());
        request.getAssignments().forEach(a -> recipientIds.add(a.getProviderId()));
        Map<UUID, RecipientDto> people = new HashMap<>();
        for (RecipientDto dto : recipients.findByIds(recipientIds)) {
            people.put(dto.id(), dto);
        }
        Map<UUID, String> names = new HashMap<>();
        people.forEach((id, dto) -> names.put(id, dto.displayName()));
        Map<UUID, String> cities = recipients.findCitiesByIds(Set.of(request.getRequesterId()));
        Map<UUID, String> phones = recipients.findPhonesByIds(recipientIds);
        Set<UUID> measureIds = new HashSet<>();
        measureIds.add(request.getMeasureId());
        request.getAssignments().stream()
                .map(Assignment::getSuggestedMeasureId)
                .filter(Objects::nonNull)
                .forEach(measureIds::add);
        Map<UUID, String> measureNames = batchMeasureNames(measureIds);

        List<AssignmentHistoryItem> history = request.getAssignments().stream()
                .sorted(Comparator.comparing(Assignment::getProposedAt))
                .map(a -> {
                    RecipientDto provider = people.get(a.getProviderId());
                    return new AssignmentHistoryItem(
                            a.getId(),
                            a.getProviderId(),
                            provider != null ? provider.displayName() : UNKNOWN_RECIPIENT,
                            provider != null ? provider.type() : null,
                            a.getStatus(),
                            toDisplay(a.getProposedAt()),
                            toDisplay(a.getRespondedAt()),
                            AppointmentView.from(a.getAppointment()),
                            a.getProviderReason(),
                            toDisplay(a.getClosedAt()),
                            provider != null ? provider.operatorCategory() : null,
                            a.getSuggestedMeasureId() != null ? measureNames.get(a.getSuggestedMeasureId()) : null,
                            phones.get(a.getProviderId()));
                })
                .toList();

        return new BancoRequestDetailView(
                toBancoSummary(request, names, cities, phones, measureNames),
                request.getRejectionReason(),
                // US#92: per una richiesta completata resta visibile l'appuntamento svolto
                AppointmentView.from(request.acceptedAppointment()
                        .or(() -> request.completedAssignment().map(Assignment::getAppointment))
                        .orElse(null)),
                history,
                request.getDetails());
    }

    private BancoRequestSummaryView toBancoSummary(ServiceRequest request,
                                                   Map<UUID, String> names,
                                                   Map<UUID, String> cities,
                                                   Map<UUID, String> phones,
                                                   Map<UUID, String> measureNames) {
        return new BancoRequestSummaryView(
                request.getId(),
                measureNames.getOrDefault(request.getMeasureId(), "Misura non disponibile"),
                request.getRequesterId(),
                names.getOrDefault(request.getRequesterId(), UNKNOWN_RECIPIENT),
                cities.getOrDefault(request.getRequesterId(), "Comune non disponibile"),
                request.getBeneficiaryType(),
                request.getHouseholdSize(),
                request.getStatus(),
                toDisplay(request.getCreatedAt()),
                toDisplay(request.getLastStatusChangeAt()),
                request.getAssignments().stream().anyMatch(Assignment::isActive),
                request.isAwaitingReassignment(),
                request.completedAssignment().map(Assignment::getStatus).orElse(null),
                phones.get(request.getRequesterId()));
    }

    /** Badge ADR-018 per il Banco: richieste in attesa senza incarico attivo. */
    @Transactional(readOnly = true)
    public long countPendingRequestsForBanco() {
        requireBanco();
        return requests.countPendingWithoutActiveAssignment();
    }

    /**
     * The same pending requests as {@link #countPendingRequestsForBanco()}, itemized
     * for the navbar notifications menu (newest first, as in the Banco list).
     */
    @Transactional(readOnly = true)
    public List<BancoRequestSummaryView> listPendingRequestsForBanco() {
        return getRequestsForBanco(null).stream()
                .filter(v -> v.status() == RequestStatus.IN_ATTESA && !v.hasActiveAssignment())
                .toList();
    }

    /** Contratto {@code requests.api} per il menu notifiche (ADR-003): stessa sorgente di {@link #listPendingRequestsForBanco()}. */
    @Override
    @Transactional(readOnly = true)
    public List<PendingRequestNotificationDto> pendingRequestsForBanco() {
        return listPendingRequestsForBanco().stream()
                .map(v -> new PendingRequestNotificationDto(
                        v.id(), v.requesterName(), v.measureName(), v.createdAt()))
                .toList();
    }

    /**
     * Contratto {@code requests.api} per il menu notifiche (ADR-003): solo gli incarichi
     * ancora PROPOSTO dell'erogatore corrente, senza esporre l'enum di dominio all'esterno.
     */
    @Override
    @Transactional(readOnly = true)
    public List<PendingAssignmentNotificationDto> pendingAssignmentsForCurrentProvider() {
        return getAssignmentsForCurrentProvider().stream()
                .filter(v -> v.status() == AssignmentStatus.PROPOSTO)
                .map(v -> new PendingAssignmentNotificationDto(
                        v.measureName(), v.requesterCity(), v.proposedAt()))
                .toList();
    }

    // --- Banco: US#38 assegnazione a un erogatore ---

    /**
     * US#38: erogatori a cui il Banco può proporre la richiesta, dal più vicino all'OPT richiedente
     * (US#18), poi per nome. Sono quelli attivi che offrono la misura richiesta, esclusa la OPT richiedente.
     * Ognuno porta le coordinate del proprio comune, usate dal browser per la distanza su strada.
     * Elenco vuoto se la richiesta non è assegnabile (non in attesa o con un incarico attivo).
     */
    @Transactional(readOnly = true)
    public List<ProviderOptionView> getAssignableProvidersForBanco(String rawRequestId) {
        requireBanco();
        ServiceRequest request = loadRequestForBanco(rawRequestId);
        if (!request.isAssignable()) {
            return List.of();
        }
        List<RecipientDto> candidates = eligibleProviders(request);
        if (candidates.isEmpty()) {
            return List.of();
        }
        Set<UUID> candidateIds = candidates.stream().map(RecipientDto::id).collect(Collectors.toSet());
        Map<UUID, String> cities = recipients.findCitiesByIds(candidateIds);
        Map<UUID, Double> distances = recipients.findDistancesFromRequester(
                request.getRequesterId(), candidateIds);
        Map<UUID, GeoPointDto> coordinates = recipients.findCoordinatesByIds(candidateIds);
        // US#93: esito dell'ultimo incarico chiuso da ciascun erogatore su questa richiesta (rifiuto o rinuncia)
        Map<UUID, AssignmentStatus> previousOutcomes = new HashMap<>();
        request.getAssignments().stream()
                .filter(a -> a.getStatus() == AssignmentStatus.RIFIUTATO
                        || a.getStatus() == AssignmentStatus.RINUNCIATO
                        || a.getStatus() == AssignmentStatus.SCADUTO)
                .sorted(Comparator.comparing(Assignment::getProposedAt))
                .forEach(a -> previousOutcomes.put(a.getProviderId(), a.getStatus()));
        return candidates.stream()
                .map(p -> new ProviderOptionView(
                        p.id(),
                        p.displayName(),
                        p.type(),
                        cities.getOrDefault(p.id(), "Comune non disponibile"),
                        distances.get(p.id()),
                        coordinates.get(p.id()),
                        previousOutcomes.get(p.id()),
                        p.operatorCategory()))
                .sorted(Comparator
                        .comparing(ProviderOptionView::distanceKm, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(ProviderOptionView::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * US#18: coordinate del comune dell'OPT richiedente, punto di partenza della distanza su strada
     * mostrata nel menu di assegnazione. Vuoto se il comune non è riconoscibile.
     */
    @Transactional(readOnly = true)
    public Optional<GeoPointDto> getRequesterLocationForBanco(String rawRequestId) {
        requireBanco();
        UUID requesterId = loadRequestForBanco(rawRequestId).getRequesterId();
        return Optional.ofNullable(recipients.findCoordinatesByIds(Set.of(requesterId)).get(requesterId));
    }

    /**
     * US#38: il Banco propone la richiesta a un erogatore, creando un incarico PROPOSTO.
     * L'erogatore la vede nella propria coda, con il badge degli incarichi da gestire (ADR-018).
     * L'erogatore va scelto tra quelli di {@link #getAssignableProvidersForBanco}.
     */
    @Transactional
    public void assignToProvider(String rawRequestId, UUID providerId) {
        requireBanco();
        ServiceRequest request = loadRequestForBanco(rawRequestId);
        boolean eligible = providerId != null
                && eligibleProviders(request).stream().anyMatch(p -> p.id().equals(providerId));
        if (!eligible) {
            throw new IllegalArgumentException("L'erogatore selezionato non è attivo o non offre questa misura");
        }
        request.assignTo(providerId, Instant.now());
        requests.save(request);
    }

    private List<RecipientDto> eligibleProviders(ServiceRequest request) {
        return recipients.findActiveByMeasure(request.getMeasureId()).stream()
                .filter(p -> !p.id().equals(request.getRequesterId()))
                .toList();
    }

    /** Il Banco non ha filtro di proprietà (ADR-021): id malformato o inesistente → 404 con log INFO. */
    private ServiceRequest loadRequestForBanco(String rawRequestId) {
        UUID requestId = parseRequestIdOrThrowNotFound(rawRequestId);
        return requests.findById(requestId)
                .orElseThrow(() -> {
                    log.info("Risorsa inesistente: userId={} requestId={}", currentUser.currentUserId(), requestId);
                    return new NotFoundException("Richiesta non trovata");
                });
    }

    /** Difesa in profondità (ADR-021): oltre alla regola su /banco/** nella SecurityFilterChain. */
    /**
     * ADR-035: chiude gli incarichi PROPOSTO che hanno superato il timeout configurato,
     * lasciando le relative richieste IN_ATTESA e riassegnabili dal Banco.
     *
     * @return numero di incarichi chiusi per scadenza
     */
    @Transactional
    public int expireOverdueAssignments() {
        Instant now = clock.instant();
        Instant cutoff = now.minus(assignmentTimeout);
        List<ServiceRequest> candidates = requests.findWithExpiredProposedAssignments(cutoff);
        if (candidates.isEmpty()) {
            return 0;
        }
        String reason = expirationReason();
        int expiredCount = 0;
        for (ServiceRequest request : candidates) {
            List<UUID> toExpire = request.getAssignments().stream()
                    .filter(a -> a.isExpiredAt(now, assignmentTimeout))
                    .map(Assignment::getId)
                    .toList();
            if (toExpire.isEmpty()) {
                continue;
            }
            for (UUID assignmentId : toExpire) {
                request.expireAssignment(assignmentId, reason, now);
                expiredCount++;
            }
            requests.save(request);
        }
        return expiredCount;
    }

    private void ensureNotExpired(ServiceRequest request, UUID assignmentId, Instant now) {
        Assignment assignment = request.getAssignments().stream()
                .filter(a -> a.getId().equals(assignmentId))
                .findFirst()
                .orElse(null);
        if (assignment != null && (assignment.getStatus() == AssignmentStatus.SCADUTO
                || assignment.isExpiredAt(now, assignmentTimeout))) {
            throw new IllegalStateException("L'incarico è scaduto per mancata risposta entro i termini");
        }
    }

    private String expirationReason() {
        long hours = assignmentTimeout.toHours();
        if (hours > 0 && assignmentTimeout.equals(Duration.ofHours(hours))) {
            return "Incarico scaduto per mancata risposta entro " + hours + (hours == 1 ? " ora" : " ore");
        }
        return "Incarico scaduto per mancata risposta entro i termini";
    }

    private void requireBanco() {
        if (currentUser.currentRole() != Role.BANCO) {
            throw new AccessDeniedException("Accesso consentito solo al profilo BANCO");
        }
    }

    private UUID parseRequestIdOrThrowNotFound(String rawId) {
        try {
            return UUID.fromString(rawId);
        } catch (IllegalArgumentException | NullPointerException notAUuid) {
            log.info("Risorsa inesistente: userId={} requestId={}", currentUser.currentUserId(), rawId);
            throw new NotFoundException("Richiesta non trovata");
        }
    }

    private Map<UUID, String> batchRecipientNames(Set<UUID> recipientIds) {
        Map<UUID, String> names = new HashMap<>();
        for (RecipientDto dto : recipients.findByIds(recipientIds)) {
            names.put(dto.id(), dto.displayName());
        }
        return names;
    }

    private UUID parseUuidOrThrowNotFound(String rawId) {
        try {
            return UUID.fromString(rawId);
        } catch (IllegalArgumentException notAUuid) {
            log.info("Risorsa inesistente: userId={} assignmentId={}",
                    currentUser.currentUserId(), rawId);
            throw new NotFoundException("Incarico non trovato");
        }
    }

    private ServiceRequest loadOwnedRequest(UUID assignmentId) {
        UUID me = currentUser.currentUserId();
        return requests.findByAssignmentIdAndProviderId(assignmentId, me)
                .orElseThrow(() -> {
                    if (requests.existsAssignmentById(assignmentId)) {
                        log.warn("Accesso negato: userId={} assignmentId={}", me, assignmentId);
                        auditLog.record(AuditEvent.accessDenied(me, "ASSIGNMENT", assignmentId));
                    } else {
                        log.info("Risorsa inesistente: userId={} assignmentId={}", me, assignmentId);
                    }
                    return new NotFoundException("Incarico non trovato");
                });
    }

    private Map<UUID, String> batchMeasureNames(Set<UUID> measureIds) {
        if (measureIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> names = new HashMap<>();
        for (MeasureDto measure : catalog.findByIds(measureIds)) {
            names.put(measure.id(), measure.name());
        }
        return names;
    }

    private static LocalDateTime toDisplay(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, DISPLAY_ZONE);
    }

    // --- Banco & OPT richiedente: US#29 ---

    /**
     * Cancels a request owned by the current OPT requester (IN_ATTESA or PROGRAMMATA)
     * and releases any booked availability slot (US#29, ADR-017, ADR-020).
     * Cross-user requests yield 404 with a WARN log (ADR-012, ADR-021).
     */
    @Transactional
    public void cancelAsRequester(String rawId) {
        UUID requestId = parseRequestIdOrThrowNotFound(rawId);
        UUID me = currentUser.currentUserId();
        ServiceRequest request = requests.findByIdAndRequesterId(requestId, me)
                .orElseThrow(() -> {
                    if (requests.existsById(requestId)) {
                        log.warn("Accesso negato: userId={} requestId={}", me, requestId);
                        auditLog.record(AuditEvent.accessDenied(me, "SERVICE_REQUEST", requestId));
                    } else {
                        log.info("Risorsa inesistente: userId={} requestId={}", me, requestId);
                    }
                    return new NotFoundException("Richiesta non trovata");
                });
        cancelAndReleaseSlot(request);
    }

    /**
     * Cancels a request on behalf of the Banco Alimentare (IN_ATTESA or PROGRAMMATA)
     * and releases any booked availability slot (US#29, ADR-017, ADR-020, ADR-021).
     */
    @Transactional
    public void cancelAsBanco(String rawId) {
        requireBanco();
        UUID requestId = parseRequestIdOrThrowNotFound(rawId);
        ServiceRequest request = requests.findById(requestId)
                .orElseThrow(() -> {
                    log.info("Risorsa inesistente: userId={} requestId={}", currentUser.currentUserId(), requestId);
                    return new NotFoundException("Richiesta non trovata");
                });
        cancelAndReleaseSlot(request);
    }

    private void cancelAndReleaseSlot(ServiceRequest request) {
        // Capture accepted assignment before cancel() withdraws it (ADR-020).
        Optional<UUID> acceptedAssignmentId = request.getAssignments().stream()
                .filter(a -> a.getStatus() == AssignmentStatus.ACCETTATO)
                .map(Assignment::getId)
                .findFirst();

        request.cancel(Instant.now());
        acceptedAssignmentId.ifPresent(reservations::release);
        requests.save(request);
    }

    // --- Banco: US#39 rifiuto richiesta ---

    /**
     * US#39: rifiuta una richiesta IN_ATTESA per conto del Banco Alimentare con motivazione obbligatoria,
     * ritirando l'eventuale incarico PROPOSTO (ADR-017, ADR-021).
     */
    @Transactional
    public void rejectRequest(String rawRequestId, String reason) {
        requireBanco();
        UUID requestId = parseRequestIdOrThrowNotFound(rawRequestId);
        ServiceRequest request = requests.findById(requestId)
                .orElseThrow(() -> {
                    log.info("Risorsa inesistente: userId={} requestId={}", currentUser.currentUserId(), requestId);
                    return new NotFoundException("Richiesta non trovata");
                });
        request.reject(reason, Instant.now());
        requests.save(request);
    }

}
