package it.unina.picus.reporting.application;

import it.unina.picus.reporting.domain.ReportStatus;

import java.util.UUID;

/**
 * Full report detail shown to the Banco (ADR-028), including decrypted personal data (ADR-027).
 */
public record BancoReportDetailView(
        UUID operatorId,
        String operatorName,
        ReportDetailView report
) {
    /** US#116: only a report awaiting evaluation can be approved. */
    public boolean canApprove() {
        return report.status() == ReportStatus.INVIATA;
    }

    public boolean canReject() {
        return report.status() == ReportStatus.INVIATA;
    }
}
