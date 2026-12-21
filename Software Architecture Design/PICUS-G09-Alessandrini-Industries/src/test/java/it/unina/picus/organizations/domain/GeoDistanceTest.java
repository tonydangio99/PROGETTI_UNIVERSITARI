package it.unina.picus.organizations.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.data.Offset.offset;

class GeoDistanceTest {

    private static final Municipality NAPOLI = new Municipality("063049", "Napoli (NA)", 40.8518, 14.2681);
    private static final Municipality AVERSA = new Municipality("061005", "Aversa (CE)", 40.9730, 14.2063);
    private static final Municipality SALERNO = new Municipality("065116", "Salerno (SA)", 40.6824, 14.7681);

    @Test
    void napoliToAversaIsApproximatelyFifteenKilometers() {
        double distanceKm = GeoDistance.haversineKm(
                NAPOLI.latitude(), NAPOLI.longitude(),
                AVERSA.latitude(), AVERSA.longitude());

        assertThat(distanceKm).isCloseTo(15.0, offset(1.5));
        assertThat(NAPOLI.distanceKmTo(AVERSA)).isEqualTo(distanceKm);
        assertThat(AVERSA.distanceKmTo(NAPOLI)).isCloseTo(distanceKm, offset(1e-9));
    }

    @Test
    void napoliToSalernoIsApproximatelyFortySixKilometers() {
        double distanceKm = NAPOLI.distanceKmTo(SALERNO);

        assertThat(distanceKm).isCloseTo(46.1, offset(1.5));
    }

    @Test
    void identicalCoordinatesHaveZeroDistance() {
        assertThat(GeoDistance.haversineKm(40.8518, 14.2681, 40.8518, 14.2681)).isZero();
        assertThat(NAPOLI.distanceKmTo(NAPOLI)).isZero();
    }

    @Test
    void rejectsNonFiniteCoordinates() {
        assertThatThrownBy(() -> GeoDistance.haversineKm(Double.NaN, 14.2, 40.8, 14.2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GeoDistance.haversineKm(40.8, Double.POSITIVE_INFINITY, 40.8, 14.2))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
