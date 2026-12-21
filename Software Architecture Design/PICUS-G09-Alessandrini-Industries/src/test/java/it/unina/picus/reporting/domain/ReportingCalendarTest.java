package it.unina.picus.reporting.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReportingCalendarTest {

    private final ReportingCalendar calendar = new ReportingCalendar(15);

    @Test
    void previousQuarterStaysOpenUntilTheDeadline() {
        assertThat(calendar.openPeriods(LocalDate.of(2027, 1, 15)))
                .containsExactly(new ReportingPeriod(2027, 1), new ReportingPeriod(2026, 4));
        assertThat(calendar.openPeriods(LocalDate.of(2027, 1, 16)))
                .containsExactly(new ReportingPeriod(2027, 1));
    }

    @Test
    void optCalendarClosesSevenDaysAfterTheQuarterEnds() {
        ReportingCalendar optCalendar = new ReportingCalendar(7);
        ReportingPeriod q4 = new ReportingPeriod(2026, 4);

        assertThat(optCalendar.deadline(q4)).isEqualTo(LocalDate.of(2027, 1, 7));
        assertThat(optCalendar.isOpen(q4, LocalDate.of(2027, 1, 7))).isTrue();
        assertThat(optCalendar.isOpen(q4, LocalDate.of(2027, 1, 8))).isFalse();
        assertThat(optCalendar.openPeriods(LocalDate.of(2027, 1, 8)))
                .containsExactly(new ReportingPeriod(2027, 1));
    }

    @Test
    void futureAndOldPeriodsAreClosed() {
        LocalDate today = LocalDate.of(2026, 12, 8);
        assertThat(calendar.isOpen(new ReportingPeriod(2026, 4), today)).isTrue();
        assertThat(calendar.isOpen(new ReportingPeriod(2027, 1), today)).isFalse();
        assertThat(calendar.isOpen(new ReportingPeriod(2026, 3), today)).isFalse();
    }

    @Test
    void submissionWindowOpensAfterQuarterEndsAndClosesAtDeadline() {
        ReportingPeriod q4 = new ReportingPeriod(2026, 4);

        assertThat(calendar.submissionStart(q4)).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(calendar.isSubmittable(q4, LocalDate.of(2026, 12, 31))).isFalse();
        assertThat(calendar.isSubmittable(q4, LocalDate.of(2027, 1, 1))).isTrue();
        assertThat(calendar.isSubmittable(q4, LocalDate.of(2027, 1, 15))).isTrue();
        assertThat(calendar.isSubmittable(q4, LocalDate.of(2027, 1, 16))).isFalse();
        // Compilation (draft) stays open during the quarter.
        assertThat(calendar.isOpen(q4, LocalDate.of(2026, 11, 15))).isTrue();
    }

    @Test
    void periodCodeAndLabel() {
        ReportingPeriod p = ReportingPeriod.parse("2026-Q1");
        assertThat(p.code()).isEqualTo("2026-Q1");
        assertThat(p.label()).isEqualTo("Gennaio - Febbraio - Marzo 2026");
        assertThat(p.lastDay()).isEqualTo(LocalDate.of(2026, 3, 31));
        assertThatThrownBy(() -> ReportingPeriod.parse("2026-Q5")).isInstanceOf(IllegalArgumentException.class);
    }
}
