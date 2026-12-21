package it.unina.picus.communications.application;

import java.time.LocalDateTime;
import java.util.UUID;

/** One row of the Banco's sent list, with the "7/10" summary of US#34. Times are in Europe/Rome. */
public record SentCommunicationSummaryView(
        UUID communicationId,
        String subject,
        String targetDescription,
        LocalDateTime sentAt,
        long readCount,
        int totalRecipients) {
}
