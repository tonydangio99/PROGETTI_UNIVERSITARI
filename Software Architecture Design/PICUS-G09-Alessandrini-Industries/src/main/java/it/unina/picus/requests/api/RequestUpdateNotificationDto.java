package it.unina.picus.requests.api;

import java.time.LocalDateTime;

/**
 * Richiesta della OPT corrente aggiornata dall'ultima visita, ridotta al necessario
 * per una voce del menu notifiche: misura e data dell'ultimo cambio di stato.
 */
public record RequestUpdateNotificationDto(
        String measureName,
        LocalDateTime lastStatusChangeAt
) {
}
