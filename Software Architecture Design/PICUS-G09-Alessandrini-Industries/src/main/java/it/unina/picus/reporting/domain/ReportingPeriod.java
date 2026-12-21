package it.unina.picus.reporting.domain;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A calendar quarter (ADR-025). The code ({@code 2026-Q4}) is used in URLs,
 * the label ({@code Ottobre - Novembre - Dicembre 2026}) on the report.
 */
public record ReportingPeriod(int year, int quarter) implements Comparable<ReportingPeriod> {

    private static final Pattern CODE = Pattern.compile("(\\d{4})-Q([1-4])");
    private static final String[] MONTHS = {
            "Gennaio - Febbraio - Marzo",
            "Aprile - Maggio - Giugno",
            "Luglio - Agosto - Settembre",
            "Ottobre - Novembre - Dicembre"
    };

    public ReportingPeriod {
        if (quarter < 1 || quarter > 4) {
            throw new IllegalArgumentException("Trimestre non valido: " + quarter);
        }
    }

    public static ReportingPeriod containing(LocalDate date) {
        return new ReportingPeriod(date.getYear(), (date.getMonthValue() - 1) / 3 + 1);
    }

    /** Parses a code such as {@code 2026-Q4}. */
    public static ReportingPeriod parse(String code) {
        Matcher m = code == null ? null : CODE.matcher(code.trim());
        if (m == null || !m.matches()) {
            throw new IllegalArgumentException("Periodo non valido: " + code);
        }
        return new ReportingPeriod(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
    }

    public String code() {
        return year + "-Q" + quarter;
    }

    /** Short display label such as {@code 2026 – T4} (US#91, US#117, US#118). */
    public String shortLabel() {
        return year + " – T" + quarter;
    }

    public String label() {
        return MONTHS[quarter - 1] + " " + year;
    }

    public LocalDate firstDay() {
        return LocalDate.of(year, (quarter - 1) * 3 + 1, 1);
    }

    public LocalDate lastDay() {
        return firstDay().plusMonths(3).minusDays(1);
    }

    public ReportingPeriod previous() {
        return quarter == 1 ? new ReportingPeriod(year - 1, 4) : new ReportingPeriod(year, quarter - 1);
    }

    @Override
    public int compareTo(ReportingPeriod other) {
        return year != other.year ? Integer.compare(year, other.year) : Integer.compare(quarter, other.quarter);
    }
}
