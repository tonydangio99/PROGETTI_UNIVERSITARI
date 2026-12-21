package it.unina.picus.organizations.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * White-box tests of {@link Municipality}: one case for each condition of the compact
 * constructor that the existing suite never made true (JaCoCo report).
 */
class MunicipalityWhiteBoxTest {

    private static final double LAT = 40.8518;
    private static final double LON = 14.2681;

    @Test
    void rejectsMissingOrBlankIstatCode() {
        assertThatThrownBy(() -> new Municipality(null, "Napoli (NA)", LAT, LON))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ISTAT");
        assertThatThrownBy(() -> new Municipality("   ", "Napoli (NA)", LAT, LON))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ISTAT");
    }

    @Test
    void rejectsMissingOrBlankName() {
        assertThatThrownBy(() -> new Municipality("063049", null, LAT, LON))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("nome");
        assertThatThrownBy(() -> new Municipality("063049", "  ", LAT, LON))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("nome");
    }

    @Test
    void rejectsInvalidLatitude() {
        assertThatThrownBy(() -> new Municipality("063049", "Napoli (NA)", Double.NaN, LON))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Latitudine");
        assertThatThrownBy(() -> new Municipality("063049", "Napoli (NA)", -90.5, LON))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Latitudine");
        assertThatThrownBy(() -> new Municipality("063049", "Napoli (NA)", 90.5, LON))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Latitudine");
    }

    @Test
    void rejectsInvalidLongitude() {
        assertThatThrownBy(() -> new Municipality("063049", "Napoli (NA)", LAT, Double.POSITIVE_INFINITY))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Longitudine");
        assertThatThrownBy(() -> new Municipality("063049", "Napoli (NA)", LAT, -180.5))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Longitudine");
        assertThatThrownBy(() -> new Municipality("063049", "Napoli (NA)", LAT, 180.5))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Longitudine");
    }

    @Test
    void acceptsBoundaryCoordinatesAndTrimsText() {
        Municipality m = new Municipality("  063049 ", " Napoli (NA) ", 90.0, -180.0);

        assertThat(m.istatCode()).isEqualTo("063049");
        assertThat(m.name()).isEqualTo("Napoli (NA)");
    }
}
