package it.unina.picus.reporting.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OptQuarterlyReportTest {

    private static final UUID OPT = UUID.randomUUID();
    private static final UUID PSICOLOGICO = UUID.randomUUID();
    private static final UUID LEGALE = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2027-01-10T10:00:00Z");

    private OptQuarterlyReport draft() {
        return OptQuarterlyReport.draft(OPT, new ReportingPeriod(2026, 4),
                List.of(new OptMeasureCount(PSICOLOGICO, "Supporto psicologico", null),
                        new OptMeasureCount(LEGALE, "Tutela legale", null)), NOW);
    }

    @Test
    void draftRequiresAtLeastOneMeasure() {
        assertThatThrownBy(() -> OptQuarterlyReport.draft(OPT, new ReportingPeriod(2026, 4), List.of(), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void missingCountBlocksSubmitButZeroDoesNot() {
        OptQuarterlyReport report = draft();
        report.updateCounts(Map.of(PSICOLOGICO, 12), NOW);

        assertThatThrownBy(() -> report.submit(NOW))
                .isInstanceOf(InvalidReportException.class)
                .satisfies(e -> assertThat(((InvalidReportException) e).getProblems())
                        .extracting(FieldProblem::field).containsExactly("lines[1].beneficiaries"));
        assertThat(report.getStatus()).isEqualTo(OptReportStatus.BOZZA);

        report.updateCounts(Map.of(LEGALE, 0), NOW);
        report.submit(NOW);

        assertThat(report.getStatus()).isEqualTo(OptReportStatus.INVIATA);
        assertThat(report.getSubmittedAt()).isEqualTo(NOW);
        assertThat(report.getReceiptNumber()).isNotBlank();
        assertThat(report.totalBeneficiaries()).isEqualTo(12);
    }

    @Test
    void negativeCountIsReportedWhileDraftingAndBlocksSubmit() {
        OptQuarterlyReport report = draft();
        report.updateCounts(Map.of(PSICOLOGICO, -1, LEGALE, 3), NOW);

        assertThat(report.draftProblems()).extracting(FieldProblem::field)
                .containsExactly("lines[0].beneficiaries");
        assertThat(report.submitProblems()).extracting(FieldProblem::field)
                .containsExactly("lines[0].beneficiaries");
        assertThatThrownBy(() -> report.submit(NOW)).isInstanceOf(InvalidReportException.class);
    }

    @Test
    void submittedReportCanBeRecompiledAndResentWithinTheWindow() {
        OptQuarterlyReport report = draft();
        report.updateCounts(Map.of(PSICOLOGICO, 5, LEGALE, 2), NOW);
        report.submit(NOW);
        String receipt = report.getReceiptNumber();

        // No history is kept: re-sending overwrites the current counts (ADR-034). Blocking
        // after the 7-day window is the application layer's job (calendar), not the domain's.
        report.updateCounts(Map.of(PSICOLOGICO, 99), NOW.plusSeconds(3600));
        report.submit(NOW.plusSeconds(3600));

        assertThat(report.getStatus()).isEqualTo(OptReportStatus.INVIATA);
        assertThat(report.getReceiptNumber()).isEqualTo(receipt);
        assertThat(report.getSubmittedAt()).isEqualTo(NOW.plusSeconds(3600));
        assertThat(report.totalBeneficiaries()).isEqualTo(101);
    }

    @Test
    void measuresAddedLaterEnterTheReportAndRemovedOnesStay() {
        OptQuarterlyReport report = draft();
        report.updateCounts(Map.of(PSICOLOGICO, 5, LEGALE, 2), NOW);
        UUID nuova = UUID.randomUUID();

        // The OPT now offers PSICOLOGICO + nuova and no longer LEGALE.
        report.addMissingMeasures(List.of(
                new OptMeasureCount(nuova, "Accoglienza", null),
                new OptMeasureCount(PSICOLOGICO, "Supporto psicologico", null)));

        // LEGALE stays (to be closed with 0), nuova enters without a count, sorted by name.
        assertThat(report.getLines()).extracting(OptMeasureCount::measureId)
                .containsExactly(nuova, PSICOLOGICO, LEGALE);
        assertThat(report.getLines().get(0).beneficiaries()).isNull();
        assertThat(report.getLines().get(2).beneficiaries()).isEqualTo(2);
        assertThatThrownBy(() -> report.submit(NOW)).isInstanceOf(InvalidReportException.class);

        report.updateCounts(Map.of(nuova, 0), NOW);
        report.submit(NOW);
        assertThat(report.totalBeneficiaries()).isEqualTo(7);
    }

    @Test
    void ageSubdivisionIsOptionalButWhenStartedMustBeCompleteAndMatchTheTotal() {
        OptQuarterlyReport report = draft();
        report.updateCounts(Map.of(PSICOLOGICO, 10, LEGALE, 0), NOW);

        // No subdivision at all: the total alone is enough.
        assertThat(report.submitProblems()).isEmpty();

        // Partial subdivision blocks the submission on every missing band.
        report.updateCountsAndAges(Map.of(), Map.of(PSICOLOGICO, new OptAgeCounts(1, null, null, null)), NOW);
        assertThat(report.submitProblems()).extracting(FieldProblem::field)
                .containsExactly("lines[0].from18to29", "lines[0].from30to64", "lines[0].over64");

        // Complete but not adding up to the measure total: problem on the total field.
        report.updateCountsAndAges(Map.of(), Map.of(PSICOLOGICO, new OptAgeCounts(1, 2, 3, 3)), NOW);
        assertThat(report.submitProblems()).extracting(FieldProblem::field)
                .containsExactly("lines[0].beneficiaries");
        assertThatThrownBy(() -> report.submit(NOW)).isInstanceOf(InvalidReportException.class);

        // Complete and matching: submits, and the subdivision stays on the line.
        report.updateCountsAndAges(Map.of(), Map.of(PSICOLOGICO, new OptAgeCounts(1, 2, 3, 4)), NOW);
        report.submit(NOW);
        assertThat(report.getStatus()).isEqualTo(OptReportStatus.INVIATA);
        assertThat(report.getLines().get(0).ages()).isEqualTo(new OptAgeCounts(1, 2, 3, 4));
        assertThat(report.getLines().get(0).ages().ageTotal()).isEqualTo(10);
    }

    @Test
    void countsForUnknownMeasuresAreIgnored() {
        OptQuarterlyReport report = draft();
        report.updateCounts(Map.of(UUID.randomUUID(), 42, PSICOLOGICO, 1), NOW);

        assertThat(report.getLines().get(0).beneficiaries()).isEqualTo(1);
        assertThat(report.totalBeneficiaries()).isNull();
    }
}
