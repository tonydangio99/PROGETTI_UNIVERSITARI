package it.unina.picus.communications.application;

import it.unina.picus.audit.api.AuditEvent;
import it.unina.picus.audit.api.AuditLog;
import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.communications.api.CommunicationNotificationQueryService;
import it.unina.picus.communications.api.UnreadCommunicationDto;
import it.unina.picus.communications.domain.Communication;
import it.unina.picus.communications.domain.CommunicationRepository;
import it.unina.picus.communications.domain.ReadReceipt;
import it.unina.picus.communications.domain.ReadReceiptRepository;
import it.unina.picus.communications.domain.ReceiptStatus;
import it.unina.picus.communications.domain.SelectionMode;
import it.unina.picus.files.api.FilePolicy;
import it.unina.picus.files.api.FileStorageService;
import it.unina.picus.files.api.InvalidFileException;
import it.unina.picus.files.api.StoredFileDto;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class CommunicationService implements CommunicationNotificationQueryService {

    private static final Logger log = LoggerFactory.getLogger(CommunicationService.class);

    /** Times are stored as Instant and shown in the Italian time zone. */
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Europe/Rome");

    /** Shown for a recipient whose account was physically removed (ADR-024). */
    static final String REMOVED_RECIPIENT = "Utente rimosso";
    public static final int MAX_ATTACHMENTS = 5;

    private final Map<SelectionMode, RecipientSelector> selectors = new EnumMap<>(SelectionMode.class);
    private final CommunicationRepository communications;
    private final ReadReceiptRepository receipts;
    private final CatalogQueryService catalog;
    private final RecipientQueryService recipients;
    private final CurrentUserProvider currentUser;
    private final FileStorageService fileStorageService;
    /** ADR-029, QS#28: registro degli accessi negati e avviso dopo tentativi ripetuti. */
    private final AuditLog auditLog;

    public CommunicationService(List<RecipientSelector> selectors,
                                CommunicationRepository communications,
                                ReadReceiptRepository receipts,
                                CatalogQueryService catalog,
                                RecipientQueryService recipients,
                                CurrentUserProvider currentUser) {
        this(selectors, communications, receipts, catalog, recipients, currentUser, null);
    }

    /** Senza registro di audit: usato dai test unitari che costruiscono il servizio a mano. */
    public CommunicationService(List<RecipientSelector> selectors,
                                CommunicationRepository communications,
                                ReadReceiptRepository receipts,
                                CatalogQueryService catalog,
                                RecipientQueryService recipients,
                                CurrentUserProvider currentUser,
                                FileStorageService fileStorageService) {
        this(selectors, communications, receipts, catalog, recipients, currentUser, fileStorageService, event -> { });
    }

    @Autowired
    public CommunicationService(List<RecipientSelector> selectors,
                                CommunicationRepository communications,
                                ReadReceiptRepository receipts,
                                CatalogQueryService catalog,
                                RecipientQueryService recipients,
                                CurrentUserProvider currentUser,
                                FileStorageService fileStorageService,
                                AuditLog auditLog) {
        for (RecipientSelector selector : selectors) {
            if (this.selectors.put(selector.mode(), selector) != null) {
                throw new IllegalStateException("Duplicate RecipientSelector for " + selector.mode());
            }
        }
        this.communications = communications;
        this.receipts = receipts;
        this.catalog = catalog;
        this.recipients = recipients;
        this.currentUser = currentUser;
        this.fileStorageService = fileStorageService;
        this.auditLog = auditLog;
    }

    /**
     * US#22: resolves the recipients with the strategy of the chosen mode (ADR-011) and, in the same
     * transaction, saves the communication and one NON_LETTO receipt per recipient (ADR-010).
     *
     * @param targetId measure id for BY_MEASURE, recipient id for SINGLE_USER, ignored for ALL_USERS
     * @return the id of the saved communication
     * @throws InvalidRecipientSelectionException if the selection resolves to no recipient
     * @throws IllegalArgumentException if subject or body are blank
     */
    @Transactional
    public UUID send(String subject, String body, SelectionMode mode, UUID targetId) {
        return sendWithAttachments(subject, body, mode, targetId, List.of());
    }

    /**
     * US#22 + US#89 (ADR-031): invia la comunicazione salvando gli allegati (massimo 5) nella stessa transazione.
     */
    @Transactional
    public UUID sendWithAttachments(String subject, String body, SelectionMode mode, UUID targetId,
                                    List<AttachmentUpload> uploads) {
        if (mode == null) {
            throw new InvalidRecipientSelectionException("Selezionare i destinatari");
        }
        RecipientSelector selector = selectors.get(mode);
        if (selector == null) {
            throw new IllegalStateException("No RecipientSelector for " + mode);
        }
        UUID target = mode == SelectionMode.ALL_USERS ? null : targetId;
        Collection<RecipientDto> resolved = distinctById(selector.resolve(target));
        if (resolved.isEmpty()) {
            throw new InvalidRecipientSelectionException("Nessun destinatario corrisponde alla selezione");
        }
        return persistCommunication(subject, body, mode, target, resolved, uploads);
    }

    /**
     * Sends to an explicit list of recipients picked one by one by the Banco
     * (SELECTED_USERS): every id must resolve to an active recipient, otherwise
     * nothing is sent; duplicates collapse into a single receipt.
     */
    @Transactional
    public UUID sendToSelectedUsers(String subject, String body, List<UUID> recipientIds) {
        return sendToSelectedUsers(subject, body, recipientIds, List.of());
    }

    @Transactional
    public UUID sendToSelectedUsers(String subject, String body, List<UUID> recipientIds,
                                     List<AttachmentUpload> uploads) {
        if (recipientIds == null || recipientIds.isEmpty()) {
            throw new InvalidRecipientSelectionException("Selezionare almeno un destinatario");
        }
        List<RecipientDto> resolved = recipientIds.stream()
                .map(id -> recipients.findByUserId(id)
                        .orElseThrow(() -> new InvalidRecipientSelectionException("Destinatario non valido")))
                .toList();
        return persistCommunication(subject, body, SelectionMode.SELECTED_USERS, null,
                distinctById(resolved), uploads);
    }

    private UUID persistCommunication(String subject, String body, SelectionMode mode, UUID target,
                                      Collection<RecipientDto> resolved, List<AttachmentUpload> uploads) {
        if (resolved.isEmpty()) {
            throw new InvalidRecipientSelectionException("Nessun destinatario corrisponde alla selezione");
        }

        List<AttachmentUpload> safeUploads = uploads == null ? List.of() : uploads;
        if (safeUploads.size() > MAX_ATTACHMENTS) {
            throw new InvalidFileException(null, "Puoi allegare al massimo " + MAX_ATTACHMENTS + " file per comunicazione");
        }

        List<UUID> attachmentIds = new ArrayList<>(safeUploads.size());
        if (!safeUploads.isEmpty()) {
            if (fileStorageService == null) {
                throw new IllegalStateException("FileStorageService non disponibile");
            }
            for (AttachmentUpload upload : safeUploads) {
                StoredFileDto stored = fileStorageService.store(
                        upload.filename(),
                        upload.contentType(),
                        upload.content(),
                        FilePolicy.ATTACHMENT
                );
                attachmentIds.add(stored.id());
            }
        }

        Communication communication = Communication.create(subject, body, mode, target, Instant.now(), attachmentIds);
        communications.save(communication);
        receipts.saveAll(resolved.stream()
                .map(r -> ReadReceipt.unread(communication.getId(), r.id()))
                .toList());
        return communication.getId();
    }

    /** Options for the "Per Misura erogata" drop-down. */
    @Transactional(readOnly = true)
    public List<MeasureDto> selectableMeasures() {
        return catalog.findActiveMeasures();
    }

    /** Options for the "Singolo Utente" drop-down: both OPT and Operatori. */
    @Transactional(readOnly = true)
    public List<RecipientDto> selectableRecipients() {
        return recipients.findAllActive();
    }

    /**
     * Unread received communications, newest first, without attachments or target
     * descriptions: the lightweight source of the navbar notifications menu.
     */
    @Transactional(readOnly = true)
    public List<InboxItemView> listUnreadForCurrentUser() {
        UUID me = currentUser.currentUserId();
        return receipts.findByRecipientId(me).stream()
                .filter(r -> r.getStatus() == ReceiptStatus.NON_LETTO)
                .flatMap(r -> communications.findById(r.getCommunicationId())
                        .map(c -> Map.entry(c, r))
                        .stream())
                .sorted(Comparator.comparing(e -> e.getKey().getSentAt(), Comparator.reverseOrder()))
                .map(e -> new InboxItemView(
                        e.getKey().getId(), e.getKey().getSubject(), e.getKey().getBody(), "",
                        toDisplay(e.getKey().getSentAt()), e.getValue().getStatus(), toDisplay(e.getValue().getReadAt())))
                .toList();
    }

    /** Contratto {@code communications.api} per il menu notifiche (ADR-003): stessa sorgente di {@link #listUnreadForCurrentUser()}. */
    @Override
    @Transactional(readOnly = true)
    public List<UnreadCommunicationDto> unreadNotificationsForCurrentUser() {
        return listUnreadForCurrentUser().stream()
                .map(v -> new UnreadCommunicationDto(v.communicationId(), v.subject(), v.sentAt()))
                .toList();
    }

    /** US#25: the communications received by the current OPT or Operatore, newest first. */
    @Transactional(readOnly = true)
    public List<InboxItemView> getInboxForCurrentUser() {
        UUID me = currentUser.currentUserId();
        List<Map.Entry<Communication, ReadReceipt>> items = receipts.findByRecipientId(me).stream()
                .flatMap(r -> communications.findById(r.getCommunicationId())
                        .map(c -> Map.entry(c, r))
                        .stream())
                .toList();
        Map<UUID, String> names = targetNames(items.stream().map(Map.Entry::getKey).toList());
        return items.stream()
                .map(e -> inboxItem(e.getKey(), e.getValue(), names))
                .sorted(Comparator.comparing(InboxItemView::sentAt).reversed())
                .toList();
    }

    /**
     * Same as {@link #open(UUID)} for an id taken from the URL. An id that is not a UUID is a
     * non-existent resource (ADR-012): INFO log and the same 404 as any other missing communication.
     */
    @Transactional
    public InboxItemView open(String rawCommunicationId) {
        UUID communicationId;
        try {
            communicationId = UUID.fromString(rawCommunicationId);
        } catch (IllegalArgumentException notAUuid) {
            log.info("Risorsa inesistente: userId={} communicationId={}",
                    currentUser.currentUserId(), rawCommunicationId);
            throw new NotFoundException("Comunicazione non trovata");
        }
        return open(communicationId);
    }

    /**
     * US#25: opens a received communication and marks it LETTO the first time (ADR-009).
     * The receipt of the pair (communication, current user) is looked up first, so the text of a
     * communication sent to someone else is never loaded (ADR-012). Both "not yours" and
     * "does not exist" end in the same 404; only the log tells them apart.
     *
     * @throws NotFoundException if the current user is not a recipient or the id does not exist
     */
    @Transactional
    public InboxItemView open(UUID communicationId) {
        UUID me = currentUser.currentUserId();
        ReadReceipt receipt = receipts.findByCommunicationIdAndRecipientId(communicationId, me)
                .orElseThrow(() -> {
                    if (communications.existsById(communicationId)) {
                        log.warn("Accesso negato: userId={} communicationId={}", me, communicationId);
                        auditLog.record(AuditEvent.accessDenied(me, "COMMUNICATION", communicationId));
                    } else {
                        log.info("Risorsa inesistente: userId={} communicationId={}", me, communicationId);
                    }
                    return new NotFoundException("Comunicazione non trovata");
                });

        if (receipt.markRead(Instant.now())) {
            receipts.save(receipt);
        }
        Communication communication = communications.findById(communicationId)
                .orElseThrow(() -> new NotFoundException("Comunicazione non trovata"));
        return inboxItem(communication, receipt, targetNames(List.of(communication)));
    }

    /** US#34: every sent communication with its read summary, newest first. */
    @Transactional(readOnly = true)
    public List<SentCommunicationSummaryView> getAllSentCommunications() {
        List<Communication> sent = communications.findAllOrderBySentAtDesc();
        Map<UUID, String> names = targetNames(sent);
        return sent.stream()
                .map(c -> {
                    List<ReadReceipt> list = receipts.findByCommunicationId(c.getId());
                    return new SentCommunicationSummaryView(
                            c.getId(), c.getSubject(), describeTarget(c, names), toDisplay(c.getSentAt()),
                            countRead(list), list.size());
                })
                .toList();
    }

    /**
     * US#34: one sent communication with the state of each recipient, sorted by name. The names are
     * read in one call from organizations (ADR-009); a removed recipient is shown as "Utente rimosso"
     * (ADR-024).
     */
    @Transactional(readOnly = true)
    public SentCommunicationDetailView getSentCommunicationDetails(UUID communicationId) {
        Communication c = communications.findById(communicationId)
                .orElseThrow(() -> new NotFoundException("Comunicazione non trovata"));
        List<ReadReceipt> list = receipts.findByCommunicationId(communicationId);
        Set<UUID> ids = new HashSet<>();
        list.forEach(r -> ids.add(r.getRecipientId()));
        if (c.getSelectionMode() == SelectionMode.SINGLE_USER && c.getSelectionTargetId() != null) {
            ids.add(c.getSelectionTargetId());
        }
        Map<UUID, String> names = namesOf(ids);
        return new SentCommunicationDetailView(
                c.getId(), c.getSubject(), c.getBody(), describeTarget(c, names), toDisplay(c.getSentAt()),
                countRead(list),
                list.stream()
                        .map(r -> new ReceiptView(nameOf(r.getRecipientId(), names), r.getStatus(),
                                toDisplay(r.getReadAt())))
                        .sorted(Comparator.comparing(ReceiptView::recipientDisplayName, String.CASE_INSENSITIVE_ORDER))
                        .toList(),
                resolveAttachments(c));
    }

    @Transactional(readOnly = true)
    public AttachmentContent openAttachmentForRecipient(String rawCommunicationId, String rawFileId) {
        UUID communicationId = parseUuidOrNotFound(rawCommunicationId, "communicationId");
        UUID fileId = parseUuidOrNotFound(rawFileId, "fileId");
        UUID me = currentUser.currentUserId();

        receipts.findByCommunicationIdAndRecipientId(communicationId, me)
                .orElseThrow(() -> {
                    if (communications.existsById(communicationId)) {
                        log.warn("ACCESS_DENIED | event=ATTACHMENT_DOWNLOAD_DENIED | userId={} | communicationId={} | fileId={}",
                                me, communicationId, fileId);
                        auditLog.record(AuditEvent.accessDenied(me, "COMMUNICATION_ATTACHMENT", fileId));
                    } else {
                        log.info("Risorsa inesistente: userId={} communicationId={}", me, communicationId);
                    }
                    return new NotFoundException("Allegato non trovato");
                });

        Communication communication = communications.findById(communicationId)
                .orElseThrow(() -> new NotFoundException("Allegato non trovato"));
        if (!communication.getAttachmentFileIds().contains(fileId)) {
            log.warn("ACCESS_DENIED | event=ATTACHMENT_NOT_IN_COMMUNICATION | userId={} | communicationId={} | fileId={}",
                    me, communicationId, fileId);
            auditLog.record(AuditEvent.accessDenied(me, "COMMUNICATION_ATTACHMENT", fileId));
            throw new NotFoundException("Allegato non trovato");
        }
        return loadAttachmentContent(fileId);
    }

    @Transactional(readOnly = true)
    public AttachmentContent openAttachmentForBanco(UUID communicationId, UUID fileId) {
        Communication communication = communications.findById(communicationId)
                .orElseThrow(() -> new NotFoundException("Comunicazione non trovata"));
        if (!communication.getAttachmentFileIds().contains(fileId)) {
            throw new NotFoundException("Allegato non trovato");
        }
        return loadAttachmentContent(fileId);
    }

    /** Navbar badge of US#25: NON_LETTO communications of the current user. */
    @Transactional(readOnly = true)
    public long countUnreadForCurrentUser() {
        return receipts.countByRecipientIdAndStatus(currentUser.currentUserId(), ReceiptStatus.NON_LETTO);
    }

    private InboxItemView inboxItem(Communication c, ReadReceipt r, Map<UUID, String> names) {
        return new InboxItemView(c.getId(), c.getSubject(), c.getBody(), describeTarget(c, names),
                toDisplay(c.getSentAt()), r.getStatus(), toDisplay(r.getReadAt()), resolveAttachments(c));
    }

    private List<AttachmentView> resolveAttachments(Communication c) {
        if (fileStorageService == null || c.getAttachmentFileIds().isEmpty()) {
            return List.of();
        }
        return c.getAttachmentFileIds().stream()
                .map(fileStorageService::metadata)
                .map(dto -> new AttachmentView(dto.id(), dto.filename(), dto.contentType(), dto.sizeBytes()))
                .toList();
    }

    private AttachmentContent loadAttachmentContent(UUID fileId) {
        if (fileStorageService == null) {
            throw new IllegalStateException("FileStorageService non disponibile");
        }
        StoredFileDto metadata = fileStorageService.metadata(fileId);
        try (InputStream in = fileStorageService.open(fileId)) {
            return new AttachmentContent(metadata.filename(), metadata.contentType(), in.readAllBytes());
        } catch (IOException ex) {
            throw new IllegalStateException("Impossibile leggere l'allegato: " + fileId, ex);
        }
    }

    private UUID parseUuidOrNotFound(String raw, String field) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            log.info("Risorsa inesistente: userId={} {}={}", currentUser.currentUserId(), field, raw);
            throw new NotFoundException("Allegato non trovato");
        }
    }

    public record AttachmentUpload(String filename, String contentType, InputStream content) {}

    public record AttachmentContent(String filename, String contentType, byte[] data) {}

    /**
     * Readable recipients of a communication, rebuilt from selectionMode and selectionTargetId.
     * For SINGLE_USER the name comes from {@code names}, filled by {@link #targetNames}.
     */
    private String describeTarget(Communication c, Map<UUID, String> names) {
        return switch (c.getSelectionMode()) {
            case ALL_USERS -> "Tutti gli utenti";
            case BY_MEASURE -> catalog.findById(c.getSelectionTargetId())
                    .map(m -> "Erogatori misura: " + m.name())
                    .orElse("Erogatori di una misura");
            case SINGLE_USER -> c.getSelectionTargetId() == null
                    ? "Singolo utente"
                    : nameOf(c.getSelectionTargetId(), names);
            case SELECTED_USERS -> "Utenti selezionati";
        };
    }

    /** Names of the single recipients of these communications, in one call to organizations. */
    private Map<UUID, String> targetNames(Collection<Communication> list) {
        Set<UUID> ids = new HashSet<>();
        list.stream()
                .filter(c -> c.getSelectionMode() == SelectionMode.SINGLE_USER && c.getSelectionTargetId() != null)
                .forEach(c -> ids.add(c.getSelectionTargetId()));
        return namesOf(ids);
    }

    private Map<UUID, String> namesOf(Set<UUID> ids) {
        return ids.isEmpty() ? Map.of() : recipients.findDisplayNamesByIds(ids);
    }

    private static String nameOf(UUID recipientId, Map<UUID, String> names) {
        return names.getOrDefault(recipientId, REMOVED_RECIPIENT);
    }

    private static long countRead(List<ReadReceipt> list) {
        return list.stream().filter(ReadReceipt::isRead).count();
    }

    private static LocalDateTime toDisplay(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, DISPLAY_ZONE);
    }

    private static Collection<RecipientDto> distinctById(List<RecipientDto> list) {
        Map<UUID, RecipientDto> byId = new LinkedHashMap<>();
        list.forEach(r -> byId.putIfAbsent(r.id(), r));
        return byId.values();
    }
}
