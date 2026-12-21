package it.unina.picus.organizations.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface RecipientRepository {
    List<Recipient> findAllActive();
    List<Recipient> findActiveByOfferedMeasureId(UUID measureId);
    Optional<Recipient> findById(UUID id);
    /** Active and deactivated recipients with these ids; removed ones are simply missing (ADR-024). */
    List<Recipient> findAllByIds(Collection<UUID> ids);
    /** The recipient owning the slot booked by this assignment (ADR-020). */
    Optional<Recipient> findByBookedAssignmentId(UUID assignmentId);
    /** Whether a recipient already carries this tax code, optionally ignoring one recipient (itself). */
    boolean existsByTaxCode(String taxCode, UUID excludingId);
    /**
     * Measures offered by the recipient at some moment of {@code [fromInclusive, toExclusive)},
     * according to the recorded declaration history only (the currently offered set is the
     * caller's concern). Default empty for repositories without a history.
     */
    default Set<UUID> findHistoricallyOfferedMeasureIdsDuring(UUID recipientId, LocalDate fromInclusive,
                                                              LocalDate toExclusive) {
        return Set.of();
    }
    void save(Recipient recipient);
    void deleteById(UUID id);
}
