package it.unina.picus.reporting.application;

import it.unina.picus.reporting.domain.BeneficiaryCounts;
import it.unina.picus.reporting.domain.Effort;
import it.unina.picus.reporting.domain.Employment;
import it.unina.picus.reporting.domain.FieldProblem;
import it.unina.picus.reporting.domain.PersonalData;
import it.unina.picus.reporting.domain.ReportStatus;
import it.unina.picus.reporting.domain.ServiceNetwork;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Whole report of the current Operatore, decrypted, for the sections, the summary and the receipt.
 *
 * @param problems while editable, the wrong formats and inconsistent totals to show next to the fields
 *                 (ADR-026); empty once submitted
 * @param missingOrWrong everything that still blocks the submission, for the summary page
 */
public record ReportDetailView(
        UUID id,
        String periodCode,
        String periodShortLabel,
        String periodLabel,
        LocalDate deadline,
        ReportStatus status,
        String statusLabel,
        boolean editable,
        PersonalData personalData,
        Employment employment,
        Effort effort,
        BeneficiaryCounts beneficiaries,
        ServiceNetwork serviceNetwork,
        List<FieldProblem> problems,
        List<FieldProblem> missingOrWrong,
        LocalDateTime updatedAt,
        LocalDateTime submittedAt,
        String receiptNumber,
        String rejectionReason,
        LocalDateTime approvedAt
) {
    public boolean canSubmit() {
        return editable && missingOrWrong.isEmpty();
    }

    /** Sections (1–5) without any missing or wrong field, for the progress bar. */
    public boolean sectionComplete(int section) {
        return missingOrWrong.stream().noneMatch(p -> p.section() == section);
    }
}
