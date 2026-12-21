package it.unina.picus.identity.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Public contract exposed by the identity module to other PICUS modules.
 * OPT and Operatori are listed by organizations.api.RecipientQueryService, not here (ADR-005).
 */
public interface IdentityQueryService {
    Optional<UserView> findById(UUID userId);
    Optional<UserView> findByEmail(String email);
    default boolean hasAvatar(UUID userId) {
        return false;
    }
}
