package it.unina.picus.communications.application;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** A sent communication with the state of every recipient (US#34). Times are in Europe/Rome. */
public record SentCommunicationDetailView(
        UUID communicationId,
        String subject,
        String body,
        String targetDescription,
        LocalDateTime sentAt,
        long readCount,
        List<ReceiptView> receipts,
        List<AttachmentView> attachments) {

    public SentCommunicationDetailView(UUID communicationId, String subject, String body, String targetDescription,
                                       LocalDateTime sentAt, long readCount, List<ReceiptView> receipts) {
        this(communicationId, subject, body, targetDescription, sentAt, readCount, receipts, List.of());
    }
}
