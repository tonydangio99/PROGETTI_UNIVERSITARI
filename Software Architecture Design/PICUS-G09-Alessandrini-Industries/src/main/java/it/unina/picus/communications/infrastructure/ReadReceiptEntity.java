package it.unina.picus.communications.infrastructure;

import it.unina.picus.communications.domain.ReceiptStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

/**
 * Unique (communication, recipient) pair and index on (recipient, status), as required by ADR-009.
 * communication_id has a foreign key to communications: same module, so ADR-006 does not apply here.
 */
@Entity
@Table(name = "read_receipts",
        uniqueConstraints = @UniqueConstraint(columnNames = {"communication_id", "recipient_id"}),
        indexes = @Index(name = "idx_read_receipts_recipient_status", columnList = "recipient_id, status"))
class ReadReceiptEntity {

    @Id
    private UUID id;

    // Named explicitly because the join column below maps the same column: Hibernate needs one name.
    @Column(name = "communication_id", nullable = false)
    private UUID communicationId;

    // Read-only mapping of the same column, only to get the foreign key: the code uses communicationId.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "communication_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_read_receipts_communication"))
    private CommunicationEntity communication;

    @Column(nullable = false)
    private UUID recipientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReceiptStatus status;

    private Instant readAt;

    protected ReadReceiptEntity() {
    }

    ReadReceiptEntity(UUID id, UUID communicationId, UUID recipientId, ReceiptStatus status, Instant readAt) {
        this.id = id;
        this.communicationId = communicationId;
        this.recipientId = recipientId;
        this.status = status;
        this.readAt = readAt;
    }

    UUID getId() { return id; }
    UUID getCommunicationId() { return communicationId; }
    UUID getRecipientId() { return recipientId; }
    ReceiptStatus getStatus() { return status; }
    Instant getReadAt() { return readAt; }
}
