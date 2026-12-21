package it.unina.picus.communications.infrastructure;

import it.unina.picus.communications.domain.SelectionMode;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "communications")
class CommunicationEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String subject;

    @Column(nullable = false, length = 5000)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SelectionMode selectionMode;

    private UUID selectionTargetId;

    @Column(nullable = false)
    private Instant sentAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "communication_attachments", joinColumns = @JoinColumn(name = "communication_id"))
    @OrderColumn(name = "position")
    @Column(name = "file_id", nullable = false)
    private List<UUID> attachmentFileIds = new ArrayList<>();

    protected CommunicationEntity() {
    }

    CommunicationEntity(UUID id, String subject, String body, SelectionMode selectionMode,
                        UUID selectionTargetId, Instant sentAt, List<UUID> attachmentFileIds) {
        this.id = id;
        this.subject = subject;
        this.body = body;
        this.selectionMode = selectionMode;
        this.selectionTargetId = selectionTargetId;
        this.sentAt = sentAt;
        this.attachmentFileIds = attachmentFileIds == null ? new ArrayList<>() : new ArrayList<>(attachmentFileIds);
    }

    UUID getId() { return id; }
    String getSubject() { return subject; }
    String getBody() { return body; }
    SelectionMode getSelectionMode() { return selectionMode; }
    UUID getSelectionTargetId() { return selectionTargetId; }
    Instant getSentAt() { return sentAt; }
    List<UUID> getAttachmentFileIds() { return attachmentFileIds; }
}
