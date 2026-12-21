package it.unina.picus.reporting.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExportJobTest {

    @Test
    void formatDefaultsToCsvAndRejectsUnknown() {
        assertThat(ExportFormat.fromParam(null)).isEqualTo(ExportFormat.CSV);
        assertThat(ExportFormat.fromParam("  ")).isEqualTo(ExportFormat.CSV);
        assertThat(ExportFormat.fromParam("csv")).isEqualTo(ExportFormat.CSV);
        assertThat(ExportFormat.fromParam("XLSX")).isEqualTo(ExportFormat.XLSX);
        assertThatThrownBy(() -> ExportFormat.fromParam("PDF"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void lifecycleTransitionsFromInCorsoToProntoOrFallito() {
        UUID actor = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-12-10T10:00:00Z");
        ExportJob job = ExportJob.start(actor, new ReportingPeriod(2026, 4), ExportFormat.CSV, t0);

        assertThat(job.getStatus()).isEqualTo(ExportStatus.IN_CORSO);
        assertThat(job.getFileId()).isNull();

        UUID fileId = UUID.randomUUID();
        Instant t1 = t0.plusSeconds(5);
        job.markReady(fileId, t1);

        assertThat(job.getStatus()).isEqualTo(ExportStatus.PRONTO);
        assertThat(job.getFileId()).isEqualTo(fileId);
        assertThat(job.getCompletedAt()).isEqualTo(t1);

        assertThatThrownBy(() -> job.markFailed("err", t1.plusSeconds(1)))
                .isInstanceOf(IllegalStateException.class);

        job.clearExpiredFile();
        assertThat(job.getFileId()).isNull();
    }

    @Test
    void failedJobTruncatesLongReason() {
        ExportJob job = ExportJob.start(UUID.randomUUID(), new ReportingPeriod(2026, 4), ExportFormat.XLSX, Instant.now());
        String longReason = "x".repeat(700);
        job.markFailed(longReason, Instant.now());

        assertThat(job.getStatus()).isEqualTo(ExportStatus.FALLITO);
        assertThat(job.getErrorMessage()).hasSize(500);
    }
}
