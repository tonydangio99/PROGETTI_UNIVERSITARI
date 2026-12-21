package it.unina.picus.organizations.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Immutable read-only projection of an OPT or Operatore's availability time slot (ADR-014, ADR-015).
 */
public record AvailabilitySlotDto(
        UUID id,
        UUID measureId,
        String measureName,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        boolean booked
) {
    public AvailabilitySlotDto(UUID id, LocalDate date, LocalTime startTime, LocalTime endTime) {
        this(id, null, null, date, startTime, endTime, false);
    }
}