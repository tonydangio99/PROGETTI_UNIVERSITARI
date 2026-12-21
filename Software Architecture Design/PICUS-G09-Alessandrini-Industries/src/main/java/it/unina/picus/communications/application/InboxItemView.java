package it.unina.picus.communications.application;

import it.unina.picus.communications.domain.ReceiptStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** One received communication as the OPT or Operatore sees it. Times are already in Europe/Rome. */
public record InboxItemView(
        UUID communicationId,
        String subject,
        String body,
        String targetDescription,
        LocalDateTime sentAt,
        ReceiptStatus status,
        LocalDateTime readAt,
        List<AttachmentView> attachments) {

    public InboxItemView(UUID communicationId, String subject, String body, String targetDescription,
                         LocalDateTime sentAt, ReceiptStatus status, LocalDateTime readAt) {
        this(communicationId, subject, body, targetDescription, sentAt, status, readAt, List.of());
    }
}
