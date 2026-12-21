package it.unina.picus.organizations.domain;

import java.util.Objects;

/**
 * Reference municipality from the ISTAT Campania dataset with WGS84 centroid coordinates (ADR-019).
 */
public record Municipality(
        String istatCode,
        String name,
        double latitude,
        double longitude
) {
    public Municipality {
        if (istatCode == null || istatCode.isBlank()) {
            throw new IllegalArgumentException("Il codice ISTAT del comune è obbligatorio");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Il nome del comune è obbligatorio");
        }
        if (!Double.isFinite(latitude) || latitude < -90.0 || latitude > 90.0) {
            throw new IllegalArgumentException("Latitudine non valida per il comune " + name);
        }
        if (!Double.isFinite(longitude) || longitude < -180.0 || longitude > 180.0) {
            throw new IllegalArgumentException("Longitudine non valida per il comune " + name);
        }
        istatCode = istatCode.trim();
        name = name.trim();
    }

    /** Computes the Haversine distance in kilometers to another municipality. */
    public double distanceKmTo(Municipality other) {
        Objects.requireNonNull(other, "Il comune di destinazione è obbligatorio");
        if (this.istatCode.equals(other.istatCode)) {
            return 0.0;
        }
        return GeoDistance.haversineKm(this.latitude, this.longitude, other.latitude, other.longitude);
    }
}
