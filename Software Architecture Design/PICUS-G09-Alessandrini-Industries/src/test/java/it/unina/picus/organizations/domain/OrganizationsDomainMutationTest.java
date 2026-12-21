package it.unina.picus.organizations.domain;

import it.unina.picus.organizations.api.RecipientType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.data.Offset.offset;

/**
 * Tests written to kill the mutants that survived the first PIT run on
 * {@code it.unina.picus.organizations.domain}. Each test names the mutant it targets.
 *
 * <p>The two "negated conditional" mutants on the identical-coordinates shortcut of
 * {@link GeoDistance#haversineKm} looked equivalent at first, but they are not: each one makes
 * the method return 0 for two different points that share only the latitude or only the
 * longitude. They are killed by the quarter-of-equator and quarter-of-meridian tests.
 */
class OrganizationsDomainMutationTest {

    private static final UUID MEASURE = UUID.randomUUID();
    private static final UUID OTHER_MEASURE = UUID.randomUUID();

    /**
     * Mutant: in {@code haversineKm} "{@code 1.0 - a}" replaced with "{@code 1.0 + a}".
     * It survived because the existing tests only use short distances, where the two
     * formulas differ by a few metres. A quarter of the equator (0,0) to (0,90) has an exact
     * expected value, pi * R / 2, while the mutant returns about 6672 km.
     * The same test also kills the negated {@code Double.compare(lon1, lon2) == 0} in the
     * identical-coordinates shortcut, which would return 0 for two points on the equator.
     */
    @Test
    void quarterOfTheEquatorIsPiTimesRadiusOverTwo() {
        double expectedKm = Math.PI * 6371.0 / 2.0; // about 10007.5 km

        assertThat(GeoDistance.haversineKm(0.0, 0.0, 0.0, 90.0)).isCloseTo(expectedKm, offset(0.001));
    }

    /**
     * Mutant: in the identical-coordinates shortcut {@code Double.compare(lat1, lat2) == 0}
     * negated. The mutant returns 0 for two points on the same meridian at different latitudes.
     * From the equator to the North Pole along a meridian the exact value is again pi * R / 2.
     */
    @Test
    void quarterOfAMeridianIsPiTimesRadiusOverTwo() {
        double expectedKm = Math.PI * 6371.0 / 2.0;

        assertThat(GeoDistance.haversineKm(0.0, 0.0, 90.0, 0.0)).isCloseTo(expectedKm, offset(0.001));
    }

    /**
     * Mutant: in {@code removeAvailability} the filter {@code slot.id().equals(slotId)}
     * replaced with "always true". It survived because no test removed a slot id the
     * recipient does not own: with the mutant the first slot found would be deleted instead
     * of rejecting the request.
     */
    @Test
    void removingAnUnknownSlotIsRejectedAndKeepsTheExistingOnes() {
        AvailabilitySlot slot = AvailabilitySlot.create(
                MEASURE, LocalDate.now().plusDays(30), LocalTime.of(9, 0), LocalTime.of(10, 0));
        Recipient recipient = new Recipient(UUID.randomUUID(), "OPT Test", RecipientType.OPT, "Napoli (NA)",
                "opt@test.it", null, Set.of(MEASURE), Set.of(slot), true);

        assertThatThrownBy(() -> recipient.removeAvailability(UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("non trovata");
        assertThat(recipient.getAvailabilities()).containsExactly(slot);
    }

    /**
     * Mutant: {@code getOfferedMeasureIds} returning an empty set.
     * It survived because no test checked the content of the offered measures.
     */
    @Test
    void offeredMeasuresAreExposedUnchanged() {
        Set<AvailabilitySlot> noSlots = Set.of();
        Recipient recipient = new Recipient(UUID.randomUUID(), "OPT Test", RecipientType.OPT, "Napoli (NA)",
                "opt@test.it", null, Set.of(MEASURE, OTHER_MEASURE), noSlots, true);

        assertThat(recipient.getOfferedMeasureIds()).containsExactlyInAnyOrder(MEASURE, OTHER_MEASURE);
    }
}
