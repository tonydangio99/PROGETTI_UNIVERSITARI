package it.unina.picus.reporting.application;

import it.unina.picus.reporting.domain.FieldProblem;
import it.unina.picus.reporting.domain.OptMeasureCount;
import it.unina.picus.reporting.domain.OptReportStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Whole OPT quarterly report of the current OPT, for the compilation form and the receipt.
 *
 * @param problems wrong counts to show next to the fields while editable (ADR-034);
 *                 missing counts only block the submission, they are not draft problems
 */
public record OptReportDetailView(
        UUID id,
        String periodCode,
        String periodShortLabel,
        String periodLabel,
        LocalDate deadline,
        OptReportStatus status,
        String statusLabel,
        boolean editable,
        List<OptMeasureCount> lines,
        List<FieldProblem> problems,
        LocalDateTime updatedAt,
        LocalDateTime submittedAt,
        String receiptNumber
) {

    /** Sum of the typed counts, or null while at least one measure has no count yet. */
    public Integer totalBeneficiaries() {
        int total = 0;
        for (OptMeasureCount line : lines) {
            if (line.beneficiaries() == null) {
                return null;
            }
            total += line.beneficiaries();
        }
        return total;
    }
}
