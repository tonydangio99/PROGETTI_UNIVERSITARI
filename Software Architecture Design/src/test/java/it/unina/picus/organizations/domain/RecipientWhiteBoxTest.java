package it.unina.picus.organizations.domain;

import it.unina.picus.organizations.api.RecipientType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * White-box tests of the {@link Recipient} aggregate: the cases are chosen from the branches
 * the JaCoCo report showed as uncovered (constructor defaults, validation in
 * {@code addAvailabilities}, availability status and the filters of {@code matchesAvailability}).
 * Dates are relative to today because the aggregate compares slots with {@code LocalDateTime.now()}.
 */
class RecipientWhiteBoxTest {

    private static final UUID MEASURE = UUID.randomUUID();
    private static final UUID OTHER_MEASURE = UUID.randomUUID();
    private static final LocalDate FUTURE = LocalDate.now().plusDays(30);
    private static final LocalDate PAST = LocalDate.now().minusDays(30);

    private static AvailabilitySlot slot(UUID measure, LocalDate date, int startHour, int endHour) {
        return AvailabilitySlot.create(measure, date, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0));
    }

    private static AvailabilitySlot freeFuture() {
        return slot(MEASURE, FUTURE, 9, 13);
    }

    private static AvailabilitySlot bookedFuture() {
        return slot(MEASURE, FUTURE, 15, 17).bookedBy(UUID.randomUUID());
    }

    private static AvailabilitySlot expired() {
        return slot(MEASURE, PAST, 9, 13);
    }

    private static Recipient recipient(boolean active, AvailabilitySlot... slots) {
        return new Recipient(UUID.randomUUID(), "OPT Test", RecipientType.OPT, "Napoli (NA)",
                "opt@test.it", null, Set.of(MEASURE, OTHER_MEASURE), Set.of(slots), active);
    }

    private static Recipient recipient(boolean temporarilyUnavailable, boolean limitReached, AvailabilitySlot... slots) {
        return new Recipient(UUID.randomUUID(), "OPT Test", RecipientType.OPT, "Napoli (NA)",
                "opt@test.it", null, Set.of(MEASURE, OTHER_MEASURE), Set.of(slots),
                temporarilyUnavailable, limitReached, true);
    }

    // ---------------------------------------------------------------------------------------
    // Constructor: normalisation of optional values
    // ---------------------------------------------------------------------------------------

    @Test
    void municipalityCodeIsTrimmedAndBlankBecomesNull() {
        Set<UUID> offered = Set.of(MEASURE);
        Recipient trimmed = new Recipient(UUID.randomUUID(), "OPT", RecipientType.OPT, "Napoli (NA)",
                " 063049 ", "opt@test.it", null, offered, true);
        Recipient blank = new Recipient(UUID.randomUUID(), "OPT", RecipientType.OPT, "Napoli (NA)",
                "   ", "opt@test.it", null, offered, true);

        assertThat(trimmed.getMunicipalityCode()).isEqualTo("063049");
        assertThat(blank.getMunicipalityCode()).isNull();
    }

    @Test
    void nullCollectionsBecomeEmptySets() {
        Recipient r = new Recipient(UUID.randomUUID(), "OPT", RecipientType.OPT, "Napoli (NA)",
                "opt@test.it", null, (Set<UUID>) null, (Set<AvailabilitySlot>) null, true);

        assertThat(r.getOfferedMeasureIds()).isEmpty();
        assertThat(r.getAvailabilities()).isEmpty();
    }

    // ---------------------------------------------------------------------------------------
    // addAvailabilities: every rejected input
    // ---------------------------------------------------------------------------------------

    @Test
    void inactiveRecipientCannotAddAvailabilities() {
        Recipient r = recipient(false);

        assertThatThrownBy(() -> r.addAvailabilities(List.of(freeFuture())))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void nullOrEmptyCandidateListIsRejected() {
        Recipient r = recipient(true);

        assertThatThrownBy(() -> r.addAvailabilities(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> r.addAvailabilities(List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void measureNotOfferedIsRejected() {
        Recipient r = recipient(true);

        assertThatThrownBy(() -> r.addAvailabilities(List.of(slot(UUID.randomUUID(), FUTURE, 9, 10))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("misura");
    }

    @Test
    void candidateOverlappingAnExistingSlotIsRejected() {
        Recipient r = recipient(true, freeFuture()); // 09-13

        assertThatThrownBy(() -> r.addAvailabilities(List.of(slot(MEASURE, FUTURE, 12, 14))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("si sovrappone");
        assertThat(r.getAvailabilities()).hasSize(1);
    }

    @Test
    void candidatesOverlappingEachOtherAreRejectedAtomically() {
        Recipient r = recipient(true);

        assertThatThrownBy(() -> r.addAvailabilities(List.of(
                slot(MEASURE, FUTURE, 9, 11), slot(MEASURE, FUTURE, 10, 12))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sovrapposti");
        assertThat(r.getAvailabilities()).isEmpty();
    }

    @Test
    void adjacentCandidatesAreAdded() {
        Recipient r = recipient(true, freeFuture()); // 09-13

        r.addAvailabilities(List.of(slot(MEASURE, FUTURE, 13, 15), slot(MEASURE, FUTURE, 15, 17)));

        assertThat(r.getAvailabilities()).hasSize(3);
    }

    // ---------------------------------------------------------------------------------------
    // removeAvailability: the free-slot branch
    // ---------------------------------------------------------------------------------------

    @Test
    void freeSlotCanBeRemoved() {
        AvailabilitySlot free = freeFuture();
        Recipient r = recipient(true, free);

        r.removeAvailability(free.id());

        assertThat(r.getAvailabilities()).isEmpty();
    }

    // ---------------------------------------------------------------------------------------
    // isAvailableForNewRequests and availabilityStatusLabel: one case per outcome
    // ---------------------------------------------------------------------------------------

    @Test
    void notAvailableWhenInactiveSuspendedOrAtLimit() {
        assertThat(recipient(false, freeFuture()).isAvailableForNewRequests()).isFalse();
        assertThat(recipient(true, false, freeFuture()).isAvailableForNewRequests()).isFalse();
        assertThat(recipient(false, true, freeFuture()).isAvailableForNewRequests()).isFalse();
    }

    @Test
    void notAvailableWithOnlyExpiredOrBookedSlots() {
        assertThat(recipient(true, expired()).isAvailableForNewRequests()).isFalse();
        assertThat(recipient(true, bookedFuture()).isAvailableForNewRequests()).isFalse();
        assertThat(recipient(true, expired(), bookedFuture(), freeFuture()).isAvailableForNewRequests()).isTrue();
    }

    @Test
    void statusLabelCoversEveryState() {
        assertThat(recipient(false, freeFuture()).availabilityStatusLabel()).isEqualTo("Non attivo");
        assertThat(recipient(true, false, freeFuture()).availabilityStatusLabel()).isEqualTo("Indisponibilità temporanea");
        assertThat(recipient(false, true, freeFuture()).availabilityStatusLabel()).isEqualTo("Limite incarichi raggiunto");
        assertThat(recipient(true, expired()).availabilityStatusLabel()).isEqualTo("Nessuna fascia oraria");
        assertThat(recipient(true, expired(), bookedFuture()).availabilityStatusLabel()).isEqualTo("Tutte le fasce assegnate");
        assertThat(recipient(true, bookedFuture(), freeFuture()).availabilityStatusLabel()).isEqualTo("Disponibile");
    }

    @Test
    void sortedAvailabilitiesSkipExpiredSlotsAndAreOrdered() {
        AvailabilitySlot laterDay = slot(MEASURE, FUTURE.plusDays(1), 9, 10);
        AvailabilitySlot afternoon = slot(MEASURE, FUTURE, 15, 16);
        AvailabilitySlot morning = slot(MEASURE, FUTURE, 9, 10);
        Recipient r = recipient(true, laterDay, expired(), afternoon, morning);

        assertThat(r.getSortedAvailabilities()).containsExactly(morning, afternoon, laterDay);
    }

    // ---------------------------------------------------------------------------------------
    // matchesAvailability: date/time filter flags, measure filter, requiredAvailable
    // ---------------------------------------------------------------------------------------

    @Test
    void eachSingleDateTimeFilterActivatesTheSlotCheck() {
        Recipient r = recipient(true, freeFuture()); // 09-13 on FUTURE

        // only the date
        assertThat(r.matchesAvailability(null, null, FUTURE, null, null)).isTrue();
        assertThat(r.matchesAvailability(null, null, FUTURE.plusDays(1), null, null)).isFalse();
        // only the start time
        assertThat(r.matchesAvailability(null, null, null, LocalTime.of(10, 0), null)).isTrue();
        assertThat(r.matchesAvailability(null, null, null, LocalTime.of(8, 0), null)).isFalse();
        // only the end time
        assertThat(r.matchesAvailability(null, null, null, null, LocalTime.of(12, 0))).isTrue();
        assertThat(r.matchesAvailability(null, null, null, null, LocalTime.of(14, 0))).isFalse();
    }

    @Test
    void withoutFiltersEveryRecipientMatches() {
        assertThat(recipient(true, expired()).matchesAvailability(null, null, null, null, null)).isTrue();
    }

    @Test
    void dateFilterNeverMatchesARecipientWithoutFreeSlots() {
        Recipient r = recipient(true, expired(), bookedFuture());

        assertThat(r.matchesAvailability(null, null, FUTURE, null, null)).isFalse();
    }

    @Test
    void measureFilterIgnoresExpiredBookedAndOtherMeasureSlots() {
        AvailabilitySlot otherMeasureFree = slot(OTHER_MEASURE, FUTURE, 18, 19);
        Recipient withoutFreeSlotForMeasure = recipient(true, expired(), bookedFuture(), otherMeasureFree);
        Recipient withFreeSlotForMeasure = recipient(true, expired(), bookedFuture(), otherMeasureFree, freeFuture());

        assertThat(withoutFreeSlotForMeasure.matchesAvailability(MEASURE, true, null, null, null)).isFalse();
        assertThat(withFreeSlotForMeasure.matchesAvailability(MEASURE, true, null, null, null)).isTrue();
        assertThat(withFreeSlotForMeasure.matchesAvailability(MEASURE, null, FUTURE, LocalTime.of(9, 0), LocalTime.of(13, 0))).isTrue();
    }

    @Test
    void measureFilterOnUnavailableRecipientShortCircuits() {
        assertThat(recipient(false, freeFuture()).matchesAvailability(MEASURE, true, null, null, null)).isFalse();
    }

    @Test
    void requiredUnavailableMatchesOnlyRecipientsWithoutFreeSlotsAndWithoutFilters() {
        Recipient busy = recipient(true, bookedFuture());
        Recipient free = recipient(true, freeFuture());

        assertThat(busy.matchesAvailability(null, false, null, null, null)).isTrue();
        assertThat(free.matchesAvailability(null, false, null, null, null)).isFalse();
        assertThat(busy.matchesAvailability(null, false, FUTURE, null, null)).isFalse();
    }
}
