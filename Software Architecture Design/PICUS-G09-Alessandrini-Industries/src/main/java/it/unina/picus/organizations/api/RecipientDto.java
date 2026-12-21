package it.unina.picus.organizations.api;

import java.util.UUID;

/**
 * Read-only view of an OPT or Operatore exposed to other modules (ADR-005).
 */
public record RecipientDto(
        UUID id,
        String displayName,
        RecipientType type,
        OperatorCategory operatorCategory
) {
    public RecipientDto(UUID id, String displayName, RecipientType type) {
        this(id, displayName, type, null);
    }
}
