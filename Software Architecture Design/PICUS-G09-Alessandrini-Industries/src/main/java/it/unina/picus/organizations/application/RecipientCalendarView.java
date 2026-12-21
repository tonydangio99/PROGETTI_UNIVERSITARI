package it.unina.picus.organizations.application;

import java.util.List;
import java.util.UUID;

/**
 * Monthly calendar view of an OPT or Operatore for the Banco's detail modal.
 * Day status values:
 * - "GREEN": at least one free availability slot exists on that date
 * - "RED": availability slots were registered on that date, but all are booked/assigned
 * - "GRAY": no availability slots registered on that date
 */
public record RecipientCalendarView(
        UUID recipientId,
        String recipientName,
        String recipientTypeLabel,
        int year,
        int month,
        String monthLabel,
        int prevYear,
        int prevMonth,
        int nextYear,
        int nextMonth,
        int leadingEmptyCells,
        List<CalendarDayView> days
) {
    public record CalendarDayView(
            int dayOfMonth,
            String isoDate,
            String formattedDate,
            String status,
            List<CalendarSlotView> slots
    ) {}

    public record CalendarSlotView(
            UUID id,
            String measureName,
            String startTime,
            String endTime,
            boolean booked
    ) {}
}