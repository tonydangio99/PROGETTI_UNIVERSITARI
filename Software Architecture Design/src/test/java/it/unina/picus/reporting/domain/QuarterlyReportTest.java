package it.unina.picus.reporting.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QuarterlyReportTest {

    static final ReportingPeriod Q4 = new ReportingPeriod(2026, 4);
    static final Instant T0 = Instant.parse("2026-12-10T09:00:00Z");

    /** A draft with every section filled in and consistent totals. */
    static QuarterlyReport completeDraft() {
        QuarterlyReport r = QuarterlyReport.draft(UUID.randomUUID(), Q4, T0);
        r.updatePersonalData(new PersonalData("Mario", "Rossi", "Napoli", LocalDate.of(1980, 1, 1), "rssmra80a01f839w"), T0);
        r.updateEmployment(new Employment(OperatorType.PSICOLOGO, ContractType.CO_CO_CO, OperatorLevel.D2), T0);
        r.updateEffort(new Effort(new BigDecimal("18.50"), 120), T0);
        r.updateBeneficiaries(new BeneficiaryCounts(8, 20, 12, 8, 5, 5, 6, 4, 2, 3, 3, 1), T0);
        r.updateServiceNetwork(new ServiceNetwork(4, 2), T0);
        return r;
    }

    @Test
    void completeDraftIsSubmittedWithReceipt() {
        QuarterlyReport r = completeDraft();
        Instant at = T0.plusSeconds(60);

        r.submit(at);

        assertThat(r.getStatus()).isEqualTo(ReportStatus.INVIATA);
        assertThat(r.getSubmittedAt()).isEqualTo(at);
        assertThat(r.getReceiptNumber()).startsWith("2026-Q4-");
    }

    @Test
    void submitTwiceKeepsTheFirstReceipt() {
        QuarterlyReport r = completeDraft();
        r.submit(T0);
        String receipt = r.getReceiptNumber();

        r.submit(T0.plusSeconds(5));

        assertThat(r.getReceiptNumber()).isEqualTo(receipt);
        assertThat(r.getSubmittedAt()).isEqualTo(T0);
    }

    @Test
    void draftAcceptsMissingFieldsButSubmitListsThem() {
        QuarterlyReport r = QuarterlyReport.draft(UUID.randomUUID(), Q4, T0);

        assertThat(r.draftProblems()).isEmpty();
        assertThatThrownBy(() -> r.submit(T0))
                .isInstanceOf(InvalidReportException.class)
                .satisfies(e -> assertThat(((InvalidReportException) e).getProblems())
                        .extracting(FieldProblem::field)
                        .contains("firstName", "fiscalCode", "operatorType", "hourlyCost", "beneficiaries",
                                "householdsToPrivateServices"));
        assertThat(r.getStatus()).isEqualTo(ReportStatus.BOZZA);
    }

    // QS#32: 0 reports with inconsistent totals.
    @Test
    void genderTotalDifferentFromBeneficiariesIsReportedAndBlocksSubmit() {
        QuarterlyReport r = completeDraft();
        r.updateBeneficiaries(new BeneficiaryCounts(8, 20, 10, 8, 5, 5, 6, 4, 0, 0, 0, 0), T0);

        assertThat(r.draftProblems()).extracting(FieldProblem::field).containsExactly("genderTotal");
        assertThat(r.draftProblems().get(0).message()).contains("18").contains("20");
        assertThatThrownBy(() -> r.submit(T0)).isInstanceOf(InvalidReportException.class);
        assertThat(r.getStatus()).isEqualTo(ReportStatus.BOZZA);
    }

    @Test
    void ageTotalDifferentFromBeneficiariesIsReported() {
        QuarterlyReport r = completeDraft();
        r.updateBeneficiaries(new BeneficiaryCounts(8, 20, 12, 8, 5, 5, 6, 3, 0, 0, 0, 0), T0);

        assertThat(r.draftProblems()).extracting(FieldProblem::field).containsExactly("ageTotal");
    }

    @Test
    void categoryAboveBeneficiariesAndServicesAboveHouseholdsAreReported() {
        QuarterlyReport r = completeDraft();
        r.updateBeneficiaries(new BeneficiaryCounts(8, 20, 12, 8, 5, 5, 6, 4, 21, 0, 0, 0), T0);
        r.updateServiceNetwork(new ServiceNetwork(9, 0), T0);

        assertThat(r.draftProblems()).extracting(FieldProblem::field)
                .containsExactlyInAnyOrder("withDisabilities", "householdsToPublicServices");
    }

    @Test
    void wrongFormatsAreReportedInTheDraft() {
        QuarterlyReport r = completeDraft();
        r.updatePersonalData(new PersonalData("Mario", "Rossi", "Napoli", LocalDate.of(2027, 1, 1), "ABC"), T0);
        r.updateEffort(new Effort(new BigDecimal("-1"), -3), T0);

        assertThat(r.draftProblems()).extracting(FieldProblem::field)
                .containsExactlyInAnyOrder("fiscalCode", "birthDate", "hourlyCost", "hours");
    }

    @Test
    void submittedReportCannotBeChanged() {
        QuarterlyReport r = completeDraft();
        r.submit(T0);

        assertThatThrownBy(() -> r.updateEffort(new Effort(BigDecimal.TEN, 1), T0))
                .isInstanceOf(ReportNotEditableException.class);
    }

    // US#98: after a rejection the same report is changed and sent again with a new receipt.
    @Test
    void rejectedReportCanBeCorrectedAndSentAgain() {
        QuarterlyReport r = completeDraft();
        r.submit(T0);
        String first = r.getReceiptNumber();

        r.reject("Ore non corrette", T0.plusSeconds(3600));
        r.updateEffort(new Effort(new BigDecimal("18.50"), 100), T0.plusSeconds(7200));
        r.submit(T0.plusSeconds(7300));

        assertThat(r.getStatus()).isEqualTo(ReportStatus.INVIATA);
        assertThat(r.getReceiptNumber()).isNotEqualTo(first);
        assertThat(r.getRejectionReason()).isEqualTo("Ore non corrette");
    }

    @Test
    void rejectNeedsAReasonAndASubmittedReport() {
        QuarterlyReport r = completeDraft();
        assertThatThrownBy(() -> r.reject("motivo", T0)).isInstanceOf(IllegalStateException.class);
        r.submit(T0);
        assertThatThrownBy(() -> r.reject("  ", T0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void prefillCopiesPersonalDataEmploymentAndCostButNotHoursOrCounts() {
        QuarterlyReport previous = completeDraft();
        previous.submit(T0);
        QuarterlyReport next = QuarterlyReport.draft(previous.getOperatorId(), new ReportingPeriod(2027, 1), T0);

        next.prefillFrom(previous, T0);

        assertThat(next.getPersonalData().fiscalCode()).isEqualTo("RSSMRA80A01F839W");
        assertThat(next.getEmployment()).isEqualTo(previous.getEmployment());
        assertThat(next.getEffort().hourlyCost()).isEqualByComparingTo("18.50");
        assertThat(next.getEffort().hours()).isNull();
        assertThat(next.getBeneficiaries()).isEqualTo(BeneficiaryCounts.EMPTY);
    }

    @Test
    void personalDataIsNotPrintedInLogs() {
        assertThat(completeDraft().getPersonalData().toString()).doesNotContain("Rossi");
        assertThat(completeDraft().getEffort().toString()).doesNotContain("18.50");
    }

    @Test
    void approveMovesSubmittedReportToApprovataAndBlocksFurtherChanges() {
        QuarterlyReport r = completeDraft();
        assertThatThrownBy(() -> r.approve(T0)).isInstanceOf(IllegalStateException.class);

        r.submit(T0);
        Instant approvedAt = T0.plusSeconds(120);
        r.approve(approvedAt);

        assertThat(r.getStatus()).isEqualTo(ReportStatus.APPROVATA);
        assertThat(r.getApprovedAt()).isEqualTo(approvedAt);
        assertThat(r.getStatus().isEditable()).isFalse();
        assertThatThrownBy(() -> r.reject("tardivo", T0.plusSeconds(180))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> r.approve(T0.plusSeconds(180))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> r.submit(T0.plusSeconds(180))).isInstanceOf(ReportNotEditableException.class);
        assertThat(Q4.shortLabel()).isEqualTo("2026 – T4");
    }
}
