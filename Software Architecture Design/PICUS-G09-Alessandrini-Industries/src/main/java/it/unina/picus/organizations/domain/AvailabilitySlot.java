package it.unina.picus.organizations.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import java.util.UUID;

/**
 * Value Object representing a single availability time window on a specific date
 * for a specific offered measure (ADR-015).
 */
public record AvailabilitySlot(
        UUID id,
        UUID measureId,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        UUID bookedByAssignmentId
) {

    public AvailabilitySlot {
        Objects.requireNonNull(id, "L'identificativo della fascia oraria è obbligatorio");
        Objects.requireNonNull(measureId, "La misura associata alla disponibilità è obbligatoria");
        if (date == null) {
            throw new IllegalArgumentException("La data della disponibilità è obbligatoria");
        }
        if (startTime == null || endTime == null) {
            throw new IllegalArgumentException("L'ora di inizio e l'ora di fine sono obbligatorie");
        }
        if (startTime.getMinute() % 15 != 0 || startTime.getSecond() != 0
                || endTime.getMinute() % 15 != 0 || endTime.getSecond() != 0) {
            throw new IllegalArgumentException(
                    "Gli orari devono essere cadenzati a intervalli di 15 minuti (es. 15:00, 15:15, 15:30, 15:45)"
            );
        }
        if (!endTime.isAfter(startTime)) {
            throw new IllegalArgumentException("L'ora di fine deve essere successiva all'ora di inizio");
        }
    }

    public static AvailabilitySlot create(UUID measureId, LocalDate date, LocalTime startTime, LocalTime endTime) {
        return new AvailabilitySlot(UUID.randomUUID(), measureId, date, startTime, endTime, null);
    }

    /** True when an assignment has booked this slot (ADR-020). */
    public boolean booked() {
        return bookedByAssignmentId != null;
    }

    /** True when this slot's end date/time is at or before the given reference timestamp. */
    public boolean isExpiredAt(LocalDateTime reference) {
        Objects.requireNonNull(reference, "Il riferimento temporale è obbligatorio");
        return !LocalDateTime.of(this.date, this.endTime).isAfter(reference);
    }

    public AvailabilitySlot bookedBy(UUID assignmentId) {
        Objects.requireNonNull(assignmentId, "L'incarico che prenota la fascia oraria è obbligatorio");
        return new AvailabilitySlot(this.id, this.measureId, this.date, this.startTime, this.endTime, assignmentId);
    }

    public AvailabilitySlot released() {
        return new AvailabilitySlot(this.id, this.measureId, this.date, this.startTime, this.endTime, null);
    }

    /**
     * Two slots on the same date overlap when [start1, end1) intersects [start2, end2).
     * Adjacent slots (e.g. 09:00-13:00 and 13:00-17:00) are valid and do not overlap.
     */
    public boolean overlapsWith(AvailabilitySlot other) {
        if (!this.date.equals(other.date)) {
            return false;
        }
        return this.startTime.isBefore(other.endTime) && other.startTime.isBefore(this.endTime);
    }

    /**
     * Checks whether this unbooked availability slot covers the requested measure, date, and optional time bounds.
     */
    public boolean covers(UUID requestedMeasureId, LocalDate targetDate, LocalTime requestedStart, LocalTime requestedEnd) {
        if (booked()) {
            return false;
        }
        if (requestedMeasureId != null && !this.measureId.equals(requestedMeasureId)) {
            return false;
        }
        if (targetDate != null && !this.date.equals(targetDate)) {
            return false;
        }
        if (requestedStart != null && this.startTime.isAfter(requestedStart)) {
            return false;
        }
        if (requestedEnd != null && this.endTime.isBefore(requestedEnd)) {
            return false;
        }
        return true;
    }
}