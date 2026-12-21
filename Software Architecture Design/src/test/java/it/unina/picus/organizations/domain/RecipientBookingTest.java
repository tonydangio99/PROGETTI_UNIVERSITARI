package it.unina.picus.organizations.domain;

import it.unina.picus.organizations.api.RecipientType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Slot booking rules of the Recipient aggregate (ADR-020). */
class RecipientBookingTest {

    private final UUID measureId = UUID.randomUUID();
    private final AvailabilitySlot slot = AvailabilitySlot.create(
            measureId, LocalDate.of(2026, 12, 1), LocalTime.of(9, 0), LocalTime.of(10, 0));

    private Recipient recipient(boolean active) {
        return new Recipient(UUID.randomUUID(), "OPT Test", RecipientType.OPT, "Napoli (NA)",
                "opt@test.it", null, Set.of(measureId), Set.of(slot), active);
    }

    private AvailabilitySlot onlySlot(Recipient r) {
        return r.getAvailabilities().iterator().next();
    }

    @Test
    void bookingRecordsTheAssignment() {
        Recipient r = recipient(true);
        UUID assignmentId = UUID.randomUUID();

        r.bookAvailability(slot.id(), assignmentId);

        assertThat(onlySlot(r).booked()).isTrue();
        assertThat(onlySlot(r).bookedByAssignmentId()).isEqualTo(assignmentId);
    }

    @Test
    void aBookedSlotCannotBeBookedAgain() {
        Recipient r = recipient(true);
        r.bookAvailability(slot.id(), UUID.randomUUID());

        assertThatThrownBy(() -> r.bookAvailability(slot.id(), UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anUnknownSlotCannotBeBooked() {
        Recipient r = recipient(true);

        assertThatThrownBy(() -> r.bookAvailability(UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anInactiveRecipientCannotBeBooked() {
        Recipient r = recipient(false);

        assertThatThrownBy(() -> r.bookAvailability(slot.id(), UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(onlySlot(r).booked()).isFalse();
    }

    @Test
    void releasingFreesTheSlotOfThatAssignment() {
        Recipient r = recipient(true);
        UUID assignmentId = UUID.randomUUID();
        r.bookAvailability(slot.id(), assignmentId);

        assertThat(r.releaseByAssignment(assignmentId)).isTrue();
        assertThat(onlySlot(r).booked()).isFalse();
    }

    @Test
    void releasingAnAssignmentWithoutSlotDoesNothing() {
        Recipient r = recipient(true);
        UUID assignmentId = UUID.randomUUID();
        r.bookAvailability(slot.id(), assignmentId);

        assertThat(r.releaseByAssignment(UUID.randomUUID())).isFalse();
        assertThat(onlySlot(r).bookedByAssignmentId()).isEqualTo(assignmentId);
    }

    @Test
    void aBookedSlotCannotBeRemoved() {
        Recipient r = recipient(true);
        r.bookAvailability(slot.id(), UUID.randomUUID());

        assertThatThrownBy(() -> r.removeAvailability(slot.id()))
                .isInstanceOf(IllegalStateException.class);
    }
}
