package it.unina.picus.organizations.application;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Filter criteria for searching and ranking OPT and Operatori on the Banco page (US#15, US#16, US#18).
 */
public record ErogatoriFilter(
        UUID measureId,
        String q,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        Boolean requiredAvailable,
        String referenceMunicipalityCode,
        Double radiusKm
) {
    public static ErogatoriFilter empty() {
        return new ErogatoriFilter(null, null, null, null, null, null, null, null);
    }
}
