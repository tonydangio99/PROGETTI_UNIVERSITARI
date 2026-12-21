package it.unina.picus.communications.api;

import java.util.List;

/**
 * Query per alimentare il menu notifiche della navbar (ADR-003): espone solo
 * l'essenziale delle comunicazioni non lette, senza tipi interni del modulo.
 */
public interface CommunicationNotificationQueryService {

    /** Comunicazioni non lette dell'utente corrente, più recenti per prime. */
    List<UnreadCommunicationDto> unreadNotificationsForCurrentUser();
}
