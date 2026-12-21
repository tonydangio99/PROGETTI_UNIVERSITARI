package it.unina.picus.organizations.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * White-box tests of {@link AvailabilitySlot}: every case targets a branch left uncovered
 * by the existing suite according to the JaCoCo report (validation of the compact constructor,
 * {@code overlapsWith} and every condition of {@code covers}).
 */
class AvailabilitySlotWhiteBoxTest {

    private static final UUID MEASURE = UUID.randomUUID();
    private static final UUID OTHER_MEASURE = UUID.randomUUID();
    private static final LocalDate DAY = LocalDate.of(2026, 12, 10);

    private static AvailabilitySlot slot(LocalTime start, LocalTime end) {
        return AvailabilitySlot.create(MEASURE, DAY, start, end);
    }

    // ---------------------------------------------------------------------------------------
    // Compact constructor: one test per rejected condition
    // ---------------------------------------------------------------------------------------

    @Test
    void rejectsMissingDate() {
        assertThatThrownBy(() -> AvailabilitySlot.create(MEASURE, null, LocalTime.of(9, 0), LocalTime.of(10, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("data");
    }

    @Test
    void rejectsMissingStartTime() {
        assertThatThrownBy(() -> slot(null, LocalTime.of(10, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("obbligatorie");
    }

    @Test
    void rejectsMissingEndTime() {
        assertThatThrownBy(() -> slot(LocalTime.of(9, 0), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("obbligatorie");
    }

    @Test
    void rejectsStartMinuteNotOnQuarterHour() {
        assertThatThrownBy(() -> slot(LocalTime.of(9, 10), LocalTime.of(10, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("15 minuti");
    }

    @Test
    void rejectsStartWithSeconds() {
        assertThatThrownBy(() -> slot(LocalTime.of(9, 0, 30), LocalTime.of(10, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("15 minuti");
    }

    @Test
    void rejectsEndMinuteNotOnQuarterHour() {
        assertThatThrownBy(() -> slot(LocalTime.of(9, 0), LocalTime.of(10, 5)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("15 minuti");
    }

    @Test
    void rejectsEndWithSeconds() {
        assertThatThrownBy(() -> slot(LocalTime.of(9, 0), LocalTime.of(10, 0, 30)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("15 minuti");
    }

    @Test
    void rejectsEndEqualToStart() {
        assertThatThrownBy(() -> slot(LocalTime.of(9, 0), LocalTime.of(9, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("successiva");
    }

    @Test
    void rejectsEndBeforeStart() {
        assertThatThrownBy(() -> slot(LocalTime.of(10, 0), LocalTime.of(9, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("successiva");
    }

    // ---------------------------------------------------------------------------------------
    // overlapsWith: both operands of the && evaluated to false
    // ---------------------------------------------------------------------------------------

    @Test
    void slotEntirelyAfterTheOtherDoesNotOverlap() {
        // this.start < other.end is false
        assertThat(slot(LocalTime.of(11, 0), LocalTime.of(12, 0))
                .overlapsWith(slot(LocalTime.of(9, 0), LocalTime.of(10, 0)))).isFalse();
    }

    @Test
    void slotEntirelyBeforeTheOtherDoesNotOverlap() {
        // this.start < other.end is true, other.start < this.end is false
        assertThat(slot(LocalTime.of(9, 0), LocalTime.of(10, 0))
                .overlapsWith(slot(LocalTime.of(11, 0), LocalTime.of(12, 0)))).isFalse();
    }

    @Test
    void slotsOnDifferentDatesDoNotOverlap() {
        AvailabilitySlot otherDay = AvailabilitySlot.create(MEASURE, DAY.plusDays(1), LocalTime.of(9, 0), LocalTime.of(10, 0));
        assertThat(slot(LocalTime.of(9, 0), LocalTime.of(10, 0)).overlapsWith(otherDay)).isFalse();
    }

    @Test
    void partiallyIntersectingSlotsOverlap() {
        assertThat(slot(LocalTime.of(9, 0), LocalTime.of(11, 0))
                .overlapsWith(slot(LocalTime.of(10, 0), LocalTime.of(12, 0)))).isTrue();
    }

    // ---------------------------------------------------------------------------------------
    // covers: every guard, with its "null filter", "match" and "mismatch" outcome
    // ---------------------------------------------------------------------------------------

    private final AvailabilitySlot nineToOne = slot(LocalTime.of(9, 0), LocalTime.of(13, 0));

    @Test
    void bookedSlotCoversNothing() {
        AvailabilitySlot booked = nineToOne.bookedBy(UUID.randomUUID());
        assertThat(booked.covers(null, null, null, null)).isFalse();
    }

    @Test
    void freeSlotWithoutFiltersCoversEverything() {
        assertThat(nineToOne.covers(null, null, null, null)).isTrue();
    }

    @Test
    void coversOnlyItsOwnMeasure() {
        assertThat(nineToOne.covers(MEASURE, null, null, null)).isTrue();
        assertThat(nineToOne.covers(OTHER_MEASURE, null, null, null)).isFalse();
    }

    @Test
    void coversOnlyItsOwnDate() {
        assertThat(nineToOne.covers(null, DAY, null, null)).isTrue();
        assertThat(nineToOne.covers(null, DAY.plusDays(1), null, null)).isFalse();
    }

    @Test
    void doesNotCoverARequestStartingBeforeTheSlot() {
        assertThat(nineToOne.covers(null, null, LocalTime.of(8, 0), null)).isFalse();
        assertThat(nineToOne.covers(null, null, LocalTime.of(9, 0), null)).isTrue();
        assertThat(nineToOne.covers(null, null, LocalTime.of(10, 0), null)).isTrue();
    }

    @Test
    void doesNotCoverARequestEndingAfterTheSlot() {
        assertThat(nineToOne.covers(null, null, null, LocalTime.of(14, 0))).isFalse();
        assertThat(nineToOne.covers(null, null, null, LocalTime.of(13, 0))).isTrue();
        assertThat(nineToOne.covers(null, null, null, LocalTime.of(12, 0))).isTrue();
    }

    @Test
    void coversARequestMatchingEveryFilter() {
        assertThat(nineToOne.covers(MEASURE, DAY, LocalTime.of(10, 0), LocalTime.of(12, 0))).isTrue();
    }
}
