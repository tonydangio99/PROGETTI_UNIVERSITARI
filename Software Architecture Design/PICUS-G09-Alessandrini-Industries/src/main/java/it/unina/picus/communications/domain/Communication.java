package it.unina.picus.communications.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A message sent by the Banco together with the criterion used to pick its recipients (ADR-009).
 */
public class Communication {

    private final UUID id;
    private final String subject;
    private final String body;
    private final SelectionMode selectionMode;
    private final UUID selectionTargetId;
    private final Instant sentAt;
    private final List<UUID> attachmentFileIds;

    public Communication(UUID id, String subject, String body,
                         SelectionMode selectionMode, UUID selectionTargetId, Instant sentAt) {
        this(id, subject, body, selectionMode, selectionTargetId, sentAt, List.of());
    }

    public Communication(UUID id, String subject, String body,
                         SelectionMode selectionMode, UUID selectionTargetId, Instant sentAt,
                         List<UUID> attachmentFileIds) {
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("L'oggetto della comunicazione è obbligatorio");
        }
        if (body == null || body.isBlank()) {
            throw new IllegalArgumentException("Il testo della comunicazione è obbligatorio");
        }
        this.id = Objects.requireNonNull(id);
        this.subject = subject.trim();
        this.body = body.trim();
        this.selectionMode = Objects.requireNonNull(selectionMode);
        this.selectionTargetId = selectionTargetId;
        this.sentAt = Objects.requireNonNull(sentAt);
        this.attachmentFileIds = attachmentFileIds == null ? List.of() : List.copyOf(attachmentFileIds);
    }

    public static Communication create(String subject, String body,
                                       SelectionMode selectionMode, UUID selectionTargetId, Instant sentAt) {
        return create(subject, body, selectionMode, selectionTargetId, sentAt, List.of());
    }

    public static Communication create(String subject, String body,
                                       SelectionMode selectionMode, UUID selectionTargetId, Instant sentAt,
                                       List<UUID> attachmentFileIds) {
        return new Communication(UUID.randomUUID(), subject, body, selectionMode, selectionTargetId, sentAt, attachmentFileIds);
    }

    public UUID getId() { return id; }
    public String getSubject() { return subject; }
    public String getBody() { return body; }
    public SelectionMode getSelectionMode() { return selectionMode; }
    /** Measure id for BY_MEASURE, recipient id for SINGLE_USER, null for ALL_USERS and SELECTED_USERS. */
    public UUID getSelectionTargetId() { return selectionTargetId; }
    public Instant getSentAt() { return sentAt; }
    public List<UUID> getAttachmentFileIds() { return attachmentFileIds; }
}
