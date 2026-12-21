package it.unina.picus.organizations.api;

import java.util.UUID;

/**
 * Command contract for booking and releasing availability slots of OPT and Operatori (ADR-020).
 * It is the only write interface between modules and is used only by the requests module:
 * {@link RecipientQueryService} stays read-only.
 */
public interface AvailabilityReservationService {

    /**
     * Books a whole free slot of the recipient for the given assignment,
     * in the caller's transaction.
     *
     * @throws IllegalArgumentException if the recipient or the slot does not exist
     * @throws IllegalStateException if the slot is already booked or the recipient is not active
     */
    void reserve(UUID recipientId, UUID slotId, UUID assignmentId);

    /**
     * Frees the slot booked by the given assignment.
     * Does nothing if the assignment has not booked any slot (e.g. it was still proposed).
     */
    void release(UUID assignmentId);
}
