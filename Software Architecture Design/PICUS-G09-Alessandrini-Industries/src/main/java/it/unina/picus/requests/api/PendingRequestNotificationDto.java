package it.unina.picus.requests.api;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Richiesta in attesa di assegnazione vista dal Banco, ridotta al necessario per
 * una voce del menu notifiche: richiedente, misura, collegamento e data di invio.
 */
public record PendingRequestNotificationDto(
        UUID requestId,
        String requesterName,
        String measureName,
        LocalDateTime createdAt
) {
}
