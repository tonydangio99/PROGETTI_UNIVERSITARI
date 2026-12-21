package it.unina.picus.reporting.application;

import it.unina.picus.files.api.FileStorageService;
import it.unina.picus.files.api.StoredFileDto;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.reporting.domain.ExportFormat;
import it.unina.picus.reporting.domain.ExportJob;
import it.unina.picus.reporting.domain.ExportJobRepository;
import it.unina.picus.reporting.domain.ExportReportRepository;
import it.unina.picus.reporting.domain.ExportStatus;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Caso d'uso applicativo per l'avvio, il monitoraggio e il download dell'esportazione
 * aggregata delle schede trimestrali (US#40, QS#31, ADR-028, ADR-030).
 */
@Service
public class ReportExportService {

    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Europe/Rome");

    private final ExportJobRepository exportJobs;
    private final ExportReportRepository exportReports;
    private final ExportJobLifecycleService lifecycle;
    private final FileStorageService fileStorage;
    private final CurrentUserProvider currentUser;
    private final RecipientQueryService recipients;
    private final Clock clock;

    @Autowired
    public ReportExportService(ExportJobRepository exportJobs,
                               ExportReportRepository exportReports,
                               ExportJobLifecycleService lifecycle,
                               FileStorageService fileStorage,
                               CurrentUserProvider currentUser,
                               RecipientQueryService recipients) {
        this(exportJobs, exportReports, lifecycle, fileStorage, currentUser, recipients, Clock.system(DISPLAY_ZONE));
    }

    ReportExportService(ExportJobRepository exportJobs,
                        ExportReportRepository exportReports,
                        ExportJobLifecycleService lifecycle,
                        FileStorageService fileStorage,
                        CurrentUserProvider currentUser,
                        RecipientQueryService recipients,
                        Clock clock) {
        this.exportJobs = exportJobs;
        this.exportReports = exportReports;
        this.lifecycle = lifecycle;
        this.fileStorage = fileStorage;
        this.currentUser = currentUser;
        this.recipients = recipients;
        this.clock = clock;
    }

    public UUID requestExport(String periodCode, String formatRaw) {
        return requestExport(periodCode, null, formatRaw);
    }

    /**
     * Avvia un export asincrono per il trimestre, l'eventuale operatore e il formato indicati (ADR-030, US#40).
     * Se non ci sono schede {@code APPROVATA} corrispondenti lancia {@link NoExportDataException} senza creare job.
     * Se la coda dell'executor è satura propaga {@link ExportQueueFullException}.
     */
    public UUID requestExport(String periodCode, String rawOperatorId, String formatRaw) {
        requireBanco();
        ReportingPeriod period = ReportingPeriod.parse(periodCode);
        UUID operatorId = parseOptionalOperatorId(rawOperatorId);
        ExportFormat format = ExportFormat.fromParam(formatRaw);

        ExportJobEventListener.clearRejection();
        try {
            UUID jobId = lifecycle.createExportJob(currentUser.currentUserId(), period, operatorId, format);
            ExportQueueFullException rejected = ExportJobEventListener.takeRejection();
            if (rejected != null) {
                throw rejected;
            }
            return jobId;
        } finally {
            ExportJobEventListener.clearRejection();
        }
    }

    @Transactional(readOnly = true)
    public ExportJobView getJob(String rawJobId) {
        requireBanco();
        ExportJob job = loadJob(rawJobId);
        return toView(job);
    }

    @Transactional(readOnly = true)
    public ExportDownload openDownload(String rawJobId) {
        requireBanco();
        ExportJob job = loadJob(rawJobId);
        if (job.getStatus() != ExportStatus.PRONTO || job.getFileId() == null) {
            throw new NotFoundException("File di esportazione non disponibile");
        }
        try {
            StoredFileDto meta = fileStorage.metadata(job.getFileId());
            InputStream content = fileStorage.open(job.getFileId());
            return new ExportDownload(
                    job.getFormat().filenameFor(job.getPeriod()),
                    job.getFormat().getDownloadContentType(),
                    meta.sizeBytes(),
                    content
            );
        } catch (IllegalArgumentException ex) {
            throw new NotFoundException("File di esportazione scaduto o non trovato");
        }
    }

    /**
     * Trimestri selezionabili nel form di esportazione (trimestri con schede approvate + ultimi 8 trimestri).
     */
    @Transactional(readOnly = true)
    public List<ExportPeriodOptionView> availableExportPeriods() {
        Set<ReportingPeriod> combined = new LinkedHashSet<>(exportReports.findDistinctApprovedPeriods());
        ReportingPeriod cursor = ReportingPeriod.containing(LocalDate.now(clock.withZone(DISPLAY_ZONE)));
        for (int i = 0; i < 8; i++) {
            combined.add(cursor);
            cursor = cursor.previous();
        }
        return combined.stream()
                .sorted(Comparator.reverseOrder())
                .map(p -> new ExportPeriodOptionView(p.code(), p.year() + " – T" + p.quarter() + " (" + p.label() + ")"))
                .toList();
    }

    /**
     * Operatori selezionabili nel pannello di esportazione: operatori attivi (esclusi gli ESTERNO_OPT,
     * US#117 AC1) e operatori con almeno una scheda approvata (ordinati alfabeticamente).
     */
    @Transactional(readOnly = true)
    public List<ExportOperatorOptionView> availableExportOperators() {
        Map<UUID, String> byId = new LinkedHashMap<>();
        for (RecipientDto r : recipients.findAllActive()) {
            if (r.type() == RecipientType.OPERATORE && r.operatorCategory() != OperatorCategory.ESTERNO_OPT) {
                byId.put(r.id(), r.displayName());
            }
        }
        List<UUID> approvedOperatorIds = exportReports.findDistinctApprovedOperatorIds();
        if (!approvedOperatorIds.isEmpty()) {
            Set<UUID> approvedSet = Set.copyOf(approvedOperatorIds);
            Set<UUID> esternoOptIds = recipients.findByIds(approvedSet).stream()
                    .filter(r -> r.operatorCategory() == OperatorCategory.ESTERNO_OPT)
                    .map(RecipientDto::id)
                    .collect(Collectors.toSet());
            Map<UUID, String> names = recipients.findDisplayNamesByIds(approvedSet);
            for (UUID id : approvedSet) {
                if (!esternoOptIds.contains(id)) {
                    byId.putIfAbsent(id, names.getOrDefault(id, "Operatore"));
                }
            }
        }
        return byId.entrySet().stream()
                .map(e -> new ExportOperatorOptionView(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(ExportOperatorOptionView::label, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static UUID parseOptionalOperatorId(String rawOperatorId) {
        if (rawOperatorId == null || rawOperatorId.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(rawOperatorId.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Operatore selezionato non valido");
        }
    }

    private ExportJob loadJob(String rawJobId) {
        UUID id;
        try {
            id = UUID.fromString(rawJobId);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new NotFoundException("Esportazione non trovata");
        }
        return exportJobs.findById(id)
                .orElseThrow(() -> new NotFoundException("Esportazione non trovata"));
    }

    private void requireBanco() {
        if (currentUser.currentRole() != Role.BANCO) {
            throw new AccessDeniedException("Accesso riservato al Banco");
        }
    }

    private ExportJobView toView(ExportJob job) {
        boolean fileAvailable = false;
        if (job.getStatus() == ExportStatus.PRONTO && job.getFileId() != null) {
            try {
                fileStorage.metadata(job.getFileId());
                fileAvailable = true;
            } catch (IllegalArgumentException ignored) {
                fileAvailable = false;
            }
        }
        String operatorName = job.getOperatorId() == null
                ? "Tutti gli operatori"
                : recipients.findDisplayNamesByIds(Set.of(job.getOperatorId()))
                        .getOrDefault(job.getOperatorId(), "Operatore");
        return new ExportJobView(
                job.getId(),
                job.getPeriod().code(),
                job.getPeriod().label(),
                job.getOperatorId(),
                operatorName,
                job.getFormat(),
                job.getFormat().getLabel(),
                job.getStatus(),
                job.getStatus().getLabel(),
                job.getErrorMessage(),
                local(job.getCreatedAt()),
                local(job.getCompletedAt()),
                fileAvailable
        );
    }

    private static LocalDateTime local(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, DISPLAY_ZONE);
    }
}