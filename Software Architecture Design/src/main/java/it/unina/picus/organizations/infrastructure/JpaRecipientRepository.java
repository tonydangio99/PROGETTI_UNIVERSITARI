package it.unina.picus.organizations.infrastructure;

import it.unina.picus.organizations.domain.AvailabilitySlot;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HashSet;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Repository
public class JpaRecipientRepository implements RecipientRepository {

    private static final ZoneId HISTORY_ZONE = ZoneId.of("Europe/Rome");

    private final SpringDataRecipientRepository springRepo;
    private final SpringDataOfferedMeasureHistoryRepository historyRepo;

    public JpaRecipientRepository(SpringDataRecipientRepository springRepo,
                                  SpringDataOfferedMeasureHistoryRepository historyRepo) {
        this.springRepo = springRepo;
        this.historyRepo = historyRepo;
    }

    // The name column is encrypted (ADR-027), so SQL cannot order by it: the ciphertext order
    // would be random. Entities come back decrypted by the converter and are sorted here,
    // in memory, on the clear name (a few hundred recipients at most for PICUS).
    private static final Comparator<Recipient> BY_NAME = Comparator
            .comparing(Recipient::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(Recipient::getId);

    @Override
    public List<Recipient> findAllActive() {
        return springRepo.findByActiveTrue().stream().map(this::toDomain).sorted(BY_NAME).toList();
    }

    @Override
    public List<Recipient> findActiveByOfferedMeasureId(UUID measureId) {
        return springRepo.findByActiveTrueAndOfferedMeasureIdsContains(measureId).stream()
                .map(this::toDomain).sorted(BY_NAME).toList();
    }

    @Override
    public Optional<Recipient> findById(UUID id) {
        return springRepo.findById(id).map(this::toDomain);
    }

    @Override
    public List<Recipient> findAllByIds(Collection<UUID> ids) {
        return springRepo.findAllById(ids).stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<Recipient> findByBookedAssignmentId(UUID assignmentId) {
        return springRepo.findByBookedAssignmentId(assignmentId).map(this::toDomain);
    }

    @Override
    public boolean existsByTaxCode(String taxCode, UUID excludingId) {
        if (taxCode == null || taxCode.isBlank()) {
            return false;
        }
        // The tax code column is encrypted with a random IV per value (ADR-027), so no SQL
        // equality on the stored text can ever match: compare the decrypted values in memory.
        // This keeps the "duplicate tax code blocks creation" rule (AccountAdministrationService)
        // without the blind index / SQL unique constraint that ADR-027 rejected; the race between
        // check and insert is unchanged (there was never a DB constraint, only the email has one).
        String wanted = taxCode.trim();
        return springRepo.findAll().stream()
                .filter(e -> excludingId == null || !excludingId.equals(e.getId()))
                .map(RecipientEntity::getTaxCode)
                .anyMatch(wanted::equalsIgnoreCase);
    }

    @Override
    public void deleteById(UUID id) {
        springRepo.deleteById(id);
    }

    @Override
    public Set<UUID> findHistoricallyOfferedMeasureIdsDuring(UUID recipientId, LocalDate fromInclusive,
                                                             LocalDate toExclusive) {
        Instant start = fromInclusive.atStartOfDay(HISTORY_ZONE).toInstant();
        Instant end = toExclusive.atStartOfDay(HISTORY_ZONE).toInstant();
        return historyRepo.findByRecipientId(recipientId).stream()
                .filter(h -> h.getValidFrom().isBefore(end)
                        && (h.getValidTo() == null || h.getValidTo().isAfter(start)))
                .map(OfferedMeasureHistoryEntity::getMeasureId)
                .collect(Collectors.toSet());
    }

    @Override
    public void save(Recipient recipient) {
        recordOfferedMeasureChanges(recipient);

        Set<AvailabilityEmbeddable> availabilityEmbeddables = recipient.getAvailabilities().stream()
                .map(slot -> new AvailabilityEmbeddable(
                        slot.id(),
                        slot.measureId(),
                        slot.date(),
                        slot.startTime(),
                        slot.endTime(),
                        slot.bookedByAssignmentId()
                ))
                .collect(Collectors.toSet());

        springRepo.save(new RecipientEntity(
                recipient.getId(),
                recipient.getName(),
                recipient.getType(),
                recipient.getOperatorCategory(),
                recipient.getFirstName(),
                recipient.getLastName(),
                recipient.getGender(),
                recipient.getBirthPlace(),
                recipient.getBirthDate() == null ? null : recipient.getBirthDate().toString(),
                recipient.getTaxCode(),
                recipient.getIban(),
                recipient.getCity(),
                recipient.getMunicipalityCode(),
                recipient.getAddress(),
                recipient.getContactEmail(),
                recipient.getPhone(),
                recipient.getOfferedMeasureIds(),
                availabilityEmbeddables,
                recipient.isTemporarilyUnavailable(),
                recipient.isAssignmentLimitReached(),
                recipient.isActive(),
                recipient.getVersion()
        ));
    }

    /**
     * Keeps the offered-measures history (ADR-034) in sync with what is about to be saved:
     * measures entering the offered set open an interval now, measures leaving it close theirs.
     * A measure removed without an open interval (offered before history tracking began) is
     * recorded as offered from the epoch until now, which is the best available approximation.
     */
    private void recordOfferedMeasureChanges(Recipient recipient) {
        Set<UUID> previous = springRepo.findById(recipient.getId())
                .map(e -> new HashSet<>(e.getOfferedMeasureIds()))
                .orElseGet(HashSet::new);
        Set<UUID> current = new HashSet<>(recipient.getOfferedMeasureIds());
        Instant now = Instant.now();

        Set<UUID> added = new HashSet<>(current);
        added.removeAll(previous);
        for (UUID measureId : added) {
            historyRepo.save(new OfferedMeasureHistoryEntity(
                    UUID.randomUUID(), recipient.getId(), measureId, now, null));
        }

        Set<UUID> removed = new HashSet<>(previous);
        removed.removeAll(current);
        if (!removed.isEmpty()) {
            List<OfferedMeasureHistoryEntity> rows = historyRepo.findByRecipientId(recipient.getId());
            for (UUID measureId : removed) {
                Optional<OfferedMeasureHistoryEntity> open = rows.stream()
                        .filter(h -> h.getMeasureId().equals(measureId) && h.getValidTo() == null)
                        .findFirst();
                if (open.isPresent()) {
                    open.get().setValidTo(now);
                    historyRepo.save(open.get());
                } else {
                    historyRepo.save(new OfferedMeasureHistoryEntity(
                            UUID.randomUUID(), recipient.getId(), measureId, Instant.EPOCH, now));
                }
            }
        }
    }

    private Recipient toDomain(RecipientEntity e) {
        Set<AvailabilitySlot> slots = e.getAvailabilities().stream()
                .map(a -> new AvailabilitySlot(
                        a.getSlotId(),
                        a.getMeasureId(),
                        a.getAvailableDate(),
                        a.getStartTime(),
                        a.getEndTime(),
                        a.getBookedByAssignmentId()
                ))
                .collect(Collectors.toSet());

        return new Recipient(
                e.getId(),
                e.getName(),
                e.getType(),
                e.getOperatorCategory(),
                e.getFirstName(),
                e.getLastName(),
                e.getGender(),
                e.getBirthPlace(),
                e.getBirthDate() == null ? null : LocalDate.parse(e.getBirthDate()),
                e.getTaxCode(),
                e.getIban(),
                e.getCity(),
                e.getMunicipalityCode(),
                e.getAddress(),
                e.getContactEmail(),
                e.getPhone(),
                e.getOfferedMeasureIds(),
                slots,
                e.isTemporarilyUnavailable(),
                e.isAssignmentLimitReached(),
                e.isActive(),
                e.getVersion()
        );
    }
}
