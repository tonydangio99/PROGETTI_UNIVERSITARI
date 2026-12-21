package it.unina.picus.reporting.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Periods for which an Operatore can create a draft and submit it (ADR-025): the current quarter,
 * and the previous one until {@code deadlineDays} days after its end.
 */
public class ReportingCalendar {

    private final int deadlineDays;

    public ReportingCalendar(int deadlineDays) {
        if (deadlineDays < 0) {
            throw new IllegalArgumentException("deadlineDays deve essere >= 0");
        }
        this.deadlineDays = deadlineDays;
    }

    /** Open periods, most recent first. */
    public List<ReportingPeriod> openPeriods(LocalDate today) {
        List<ReportingPeriod> open = new ArrayList<>();
        ReportingPeriod current = ReportingPeriod.containing(today);
        open.add(current);
        ReportingPeriod previous = current.previous();
        if (!today.isAfter(deadline(previous))) {
            open.add(previous);
        }
        return open;
    }

    public boolean isOpen(ReportingPeriod period, LocalDate today) {
        return !today.isBefore(period.firstDay()) && !today.isAfter(deadline(period));
    }

    /** Last day on which a report of this period can be submitted for the first time. */
    public LocalDate deadline(ReportingPeriod period) {
        return period.lastDay().plusDays(deadlineDays);
    }

    /** First day on which a report of this period can be submitted: the day after the quarter ends. */
    public LocalDate submissionStart(ReportingPeriod period) {
        return period.lastDay().plusDays(1);
    }

    /**
     * Whether a draft of this period can be submitted on {@code today}: only after the quarter
     * has ended and within {@code deadlineDays} days from its end. Draft compilation stays
     * allowed in every open period (see {@link #isOpen}).
     */
    public boolean isSubmittable(ReportingPeriod period, LocalDate today) {
        return !today.isBefore(submissionStart(period)) && !today.isAfter(deadline(period));
    }
}
