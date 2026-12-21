package it.unina.picus.identity.api;

import java.util.UUID;

/**
 * Evento pubblicato alla creazione (o rigenerazione credenziali) di un account (ADR-023).
 * La password temporanea esiste solo in memoria nell'evento e non viene mai scritta nei log.
 */
public record AccountCreatedEvent(
        UUID accountId,
        String email,
        Role role,
        String temporaryPassword
) {}
