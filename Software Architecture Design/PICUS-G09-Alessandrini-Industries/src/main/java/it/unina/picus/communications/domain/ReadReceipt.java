package it.unina.picus.communications.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One receipt per (communication, recipient) pair (ADR-009), created NON_LETTO at send time (ADR-010).
 * It keeps only the recipient id: the name is personal data, encrypted in organizations (ADR-027),
 * and is resolved when the receipts are shown.
 */
public class ReadReceipt {

    private final UUID id;
    private final UUID communicationId;
    private final UUID recipientId;
    private ReceiptStatus status;
    private Instant readAt;

    public ReadReceipt(UUID id, UUID communicationId, UUID recipientId, ReceiptStatus status, Instant readAt) {
        this.id = Objects.requireNonNull(id);
        this.communicationId = Objects.requireNonNull(communicationId);
        this.recipientId = Objects.requireNonNull(recipientId);
        this.status = Objects.requireNonNull(status);
        this.readAt = readAt;
    }

    public static ReadReceipt unread(UUID communicationId, UUID recipientId) {
        return new ReadReceipt(UUID.randomUUID(), communicationId, recipientId, ReceiptStatus.NON_LETTO, null);
    }

    /**
     * Idempotent (ADR-009): only the first NON_LETTO to LETTO change sets the timestamp.
     *
     * @return true if the receipt changed and has to be saved
     */
    public boolean markRead(Instant now) {
        Objects.requireNonNull(now);
        if (status == ReceiptStatus.LETTO) {
            return false;
        }
        status = ReceiptStatus.LETTO;
        readAt = now;
        return true;
    }

    public boolean isRead() { return status == ReceiptStatus.LETTO; }

    public UUID getId() { return id; }
    public UUID getCommunicationId() { return communicationId; }
    public UUID getRecipientId() { return recipientId; }
    public ReceiptStatus getStatus() { return status; }
    public Instant getReadAt() { return readAt; }
}
