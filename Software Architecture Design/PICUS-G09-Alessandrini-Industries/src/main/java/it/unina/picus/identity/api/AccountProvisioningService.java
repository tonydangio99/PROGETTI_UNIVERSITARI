package it.unina.picus.identity.api;

import java.util.UUID;

/**
 * Interfaccia di comando esposta dal modulo identity verso organizations (ADR-022, ADR-023, ADR-024).
 * Separata da CurrentUserProvider per mantenere aciclico il grafo delle dipendenze.
 */
public interface AccountProvisioningService {
    void createAccount(UUID id, String email, Role role);
    void updateAccount(UUID id, String email, Role role);
    void updateOwnEmail(UUID id, String email);
    void deactivate(UUID id);
    void reactivate(UUID id);
    void deleteAccount(UUID id);
    void regenerateTemporaryPassword(UUID id);
    boolean isEmailTaken(String email, UUID excludingId);
}
