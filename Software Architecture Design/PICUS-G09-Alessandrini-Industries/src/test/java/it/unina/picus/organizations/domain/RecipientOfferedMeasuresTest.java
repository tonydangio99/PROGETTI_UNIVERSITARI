package it.unina.picus.organizations.domain;

import it.unina.picus.organizations.api.RecipientType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * US#9: l'erogatore dichiara le misure che offre. Togliendo una misura si eliminano le sue fasce libere;
 * una misura con appuntamenti già fissati non si può togliere (ADR-020).
 */
class RecipientOfferedMeasuresTest {

    private static final LocalDate NEXT_WEEK = LocalDate.of(2026, 12, 18);

    private final UUID psicologico = UUID.randomUUID();
    private final UUID legale = UUID.randomUUID();

    private Recipient recipient(Set<UUID> measures, Set<AvailabilitySlot> slots) {
        return new Recipient(UUID.randomUUID(), "OPT Caritas Aversa", RecipientType.OPT, "Aversa (CE)",
                "aversa@opt.it", null, measures, slots, true);
    }

    private static AvailabilitySlot slot(UUID measureId, int hour) {
        return AvailabilitySlot.create(measureId, NEXT_WEEK, LocalTime.of(hour, 0), LocalTime.of(hour + 1, 0));
    }

    @Test
    void addingAMeasureReplacesTheDeclaredSet() {
        Recipient recipient = recipient(Set.of(psicologico), Set.of());

        recipient.declareOfferedMeasures(Set.of(psicologico, legale));

        assertThat(recipient.getOfferedMeasureIds()).isEqualTo(Set.of(psicologico, legale));
    }

    @Test
    void removingAMeasureDeletesOnlyItsFreeSlots() {
        AvailabilitySlot psicologicoSlot = slot(psicologico, 9);
        AvailabilitySlot legaleSlot = slot(legale, 11);
        Recipient recipient = recipient(Set.of(psicologico, legale), Set.of(psicologicoSlot, legaleSlot));

        recipient.declareOfferedMeasures(Set.of(psicologico));

        assertThat(recipient.getOfferedMeasureIds()).isEqualTo(Set.of(psicologico));
        assertThat(recipient.getAvailabilities()).isEqualTo(Set.of(psicologicoSlot));
    }

    @Test
    void aMeasureWithABookedSlotCannotBeRemoved() {
        AvailabilitySlot booked = slot(legale, 11).bookedBy(UUID.randomUUID());
        AvailabilitySlot free = slot(legale, 14);
        Recipient recipient = recipient(Set.of(psicologico, legale), Set.of(booked, free));

        assertThatThrownBy(() -> recipient.declareOfferedMeasures(Set.of(psicologico)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("appuntamenti già fissati");

        assertThat(recipient.getOfferedMeasureIds()).isEqualTo(Set.of(psicologico, legale));
        assertThat(recipient.getAvailabilities()).isEqualTo(Set.of(booked, free));
    }

    @Test
    void aBookedSlotDoesNotBlockChangesToOtherMeasures() {
        AvailabilitySlot booked = slot(psicologico, 9).bookedBy(UUID.randomUUID());
        Recipient recipient = recipient(Set.of(psicologico), Set.of(booked));

        recipient.declareOfferedMeasures(Set.of(psicologico, legale));

        assertThat(recipient.getOfferedMeasureIds()).isEqualTo(Set.of(psicologico, legale));
        assertThat(recipient.bookedMeasureIds()).isEqualTo(Set.of(psicologico));
    }

    @Test
    void declaringNoMeasureIsAllowedWhenNothingIsBooked() {
        Recipient recipient = recipient(Set.of(psicologico), Set.of(slot(psicologico, 9)));

        recipient.declareOfferedMeasures(Set.of());

        assertThat(recipient.getOfferedMeasureIds()).isEqualTo(Set.of());
        assertThat(recipient.getAvailabilities()).isEqualTo(Set.of());
    }
}
