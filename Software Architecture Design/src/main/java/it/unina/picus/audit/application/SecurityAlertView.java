package it.unina.picus.audit.application;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Un avviso di sicurezza nella pagina /banco/sicurezza (ADR-029): quando è partito, per quale utente
 * (solo l'identificativo, nessun dato personale) e quanti accessi negati c'erano nei 10 minuti precedenti.
 */
public record SecurityAlertView(LocalDateTime sentAt, UUID actorId, long deniedAttempts) {
}
