package it.unina.picus.communications.application;

import it.unina.picus.communications.domain.SelectionMode;
import it.unina.picus.organizations.api.RecipientDto;

import java.util.List;
import java.util.UUID;

/**
 * Strategy that resolves the recipients of one selection mode (ADR-011).
 * Implementations are Spring beans and are discovered automatically by {@link CommunicationService}.
 */
public interface RecipientSelector {

    SelectionMode mode();

    /**
     * @param targetId measure id, recipient id or null, depending on the mode
     * @throws InvalidRecipientSelectionException if the target is missing or not valid
     */
    List<RecipientDto> resolve(UUID targetId);
}
