package it.unina.picus.communications.api;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Comunicazione non letta dall'utente corrente, ridotta al necessario per una voce
 * del menu notifiche: oggetto, collegamento alla comunicazione e data di invio.
 */
public record UnreadCommunicationDto(
        UUID communicationId,
        String subject,
        LocalDateTime sentAt
) {
}
