package it.unina.picus.organizations.web;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Web form backing object for registering OPT/Operatore availability (AC2).
 */
public class AvailabilityForm {

    private UUID measureId;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date;

    private Set<DayOfWeek> daysOfWeek = new LinkedHashSet<>();

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate rangeStart;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate rangeEnd;

    @DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
    private LocalTime startTime;

    @DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
    private LocalTime endTime;

    private Integer slotDurationMinutes;

    public UUID getMeasureId() { return measureId; }
    public void setMeasureId(UUID measureId) { this.measureId = measureId; }

    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }

    public Set<DayOfWeek> getDaysOfWeek() { return daysOfWeek; }
    public void setDaysOfWeek(Set<DayOfWeek> daysOfWeek) {
        this.daysOfWeek = (daysOfWeek != null) ? daysOfWeek : new LinkedHashSet<>();
    }

    public LocalDate getRangeStart() { return rangeStart; }
    public void setRangeStart(LocalDate rangeStart) { this.rangeStart = rangeStart; }

    public LocalDate getRangeEnd() { return rangeEnd; }
    public void setRangeEnd(LocalDate rangeEnd) { this.rangeEnd = rangeEnd; }

    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }

    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }

    public Integer getSlotDurationMinutes() { return slotDurationMinutes; }
    public void setSlotDurationMinutes(Integer slotDurationMinutes) { this.slotDurationMinutes = slotDurationMinutes; }
}