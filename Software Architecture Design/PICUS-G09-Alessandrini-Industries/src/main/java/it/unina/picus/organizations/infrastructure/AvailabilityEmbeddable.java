package it.unina.picus.organizations.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class AvailabilityEmbeddable {

    @Column(name = "slot_id", nullable = false)
    private UUID slotId;

    @Column(name = "measure_id", nullable = false)
    private UUID measureId;

    @Column(name = "available_date", nullable = false)
    private LocalDate availableDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    /** Assignment that booked this slot, null when free (ADR-020). */
    @Column(name = "booked_by_assignment_id")
    private UUID bookedByAssignmentId;

    protected AvailabilityEmbeddable() {}

    public AvailabilityEmbeddable(UUID slotId,
                                  UUID measureId,
                                  LocalDate availableDate,
                                  LocalTime startTime,
                                  LocalTime endTime,
                                  UUID bookedByAssignmentId) {
        this.slotId = slotId;
        this.measureId = measureId;
        this.availableDate = availableDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.bookedByAssignmentId = bookedByAssignmentId;
    }

    public UUID getSlotId() { return slotId; }
    public UUID getMeasureId() { return measureId; }
    public LocalDate getAvailableDate() { return availableDate; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public UUID getBookedByAssignmentId() { return bookedByAssignmentId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AvailabilityEmbeddable that)) return false;
        return Objects.equals(slotId, that.slotId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(slotId);
    }
}