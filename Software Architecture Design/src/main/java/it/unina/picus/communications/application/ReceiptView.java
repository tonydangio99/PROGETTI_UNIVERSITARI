package it.unina.picus.communications.application;

import it.unina.picus.communications.domain.ReceiptStatus;

import java.time.LocalDateTime;

/** One recipient row of US#34. readAt is in Europe/Rome and null while NON_LETTO. */
public record ReceiptView(
        String recipientDisplayName,
        ReceiptStatus status,
        LocalDateTime readAt) {
}
