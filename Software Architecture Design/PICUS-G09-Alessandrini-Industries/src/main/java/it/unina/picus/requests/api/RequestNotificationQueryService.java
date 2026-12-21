package it.unina.picus.requests.api;

import java.util.List;

/**
 * Query per alimentare il menu notifiche della navbar (ADR-003): espone solo
 * l'essenziale degli elementi in sospeso del ruolo corrente, senza tipi interni
 * del modulo (né application né domain).
 */
public interface RequestNotificationQueryService {

    /** Richieste in attesa di assegnazione per il Banco, più recenti per prime. */
    List<PendingRequestNotificationDto> pendingRequestsForBanco();

    /** Richieste della OPT corrente aggiornate dall'ultima visita. */
    List<RequestUpdateNotificationDto> unseenUpdatesForCurrentOpt();

    /** Incarichi proposti all'erogatore corrente, in attesa di risposta. */
    List<PendingAssignmentNotificationDto> pendingAssignmentsForCurrentProvider();
}
