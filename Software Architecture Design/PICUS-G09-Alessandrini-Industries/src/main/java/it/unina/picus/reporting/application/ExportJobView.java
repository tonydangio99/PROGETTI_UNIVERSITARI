package it.unina.picus.reporting.application;

import it.unina.picus.reporting.domain.ExportFormat;
import it.unina.picus.reporting.domain.ExportStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record ExportJobView(
        UUID id,
        String periodCode,
        String periodLabel,
        UUID operatorId,
        String operatorName,
        ExportFormat format,
        String formatLabel,
        ExportStatus status,
        String statusLabel,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime completedAt,
        boolean fileAvailable) {
}
