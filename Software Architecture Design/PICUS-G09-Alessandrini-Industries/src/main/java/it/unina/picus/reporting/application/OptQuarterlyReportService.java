package it.unina.picus.reporting.application;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.reporting.domain.OptAgeCounts;
import it.unina.picus.reporting.domain.OptMeasureCount;
import it.unina.picus.reporting.domain.OptQuarterlyReport;
import it.unina.picus.reporting.domain.OptQuarterlyReportRepository;
import it.unina.picus.reporting.domain.ReportingCalendar;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * US#143: the OPT compiles and submits its quarterly aggregate report (ADR-034). Every method
 * works only on the reports of the current OPT, with the uniform-404 ownership check of ADR-012.
 */
@Service
public class OptQuarterlyReportService {

    private static final Logger log = LoggerFactory.getLogger(OptQuarterlyReportService.class);
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Europe/Rome");

    private final OptQuarterlyReportRepository reports;
    private final CurrentUserProvider currentUser;
    private final RecipientQueryService recipientProfiles;
    private final CatalogQueryService catalog;
    private final ReportingCalendar calendar;
    private final Clock clock;

    @Autowired
    public OptQuarterlyReportService(OptQuarterlyReportRepository reports,
                                     CurrentUserProvider currentUser,
                                     RecipientQueryService recipientProfiles,
                                     CatalogQueryService catalog,
                                     @Value("${picus.reporting.opt-deadline-days:7}") int deadlineDays) {
        this(reports, currentUser, recipientProfiles, catalog,
                new ReportingCalendar(deadlineDays), Clock.system(DISPLAY_ZONE));
    }

    OptQuarterlyReportService(OptQuarterlyReportRepository reports, CurrentUserProvider currentUser,
                              RecipientQueryService recipientProfiles, CatalogQueryService catalog,
                              ReportingCalendar calendar, Clock clock) {
        this.reports = reports;
        this.currentUser = currentUser;
        this.recipientProfiles = recipientProfiles;
        this.catalog = catalog;
        this.calendar = calendar;
        this.clock = clock;
    }

    /** The current OPT's reports, most recent period first (/opt/report-trimestrali). */
    @Transactional(readOnly = true)
    public List<OptReportSummaryView> myReports() {
        return reports.findByOptId(currentUser.currentUserId()).stream()
                .map(r -> new OptReportSummaryView(r.getId(), r.getPeriod().code(), r.getPeriod().shortLabel(),
                        r.getPeriod().label(), r.getStatus(), r.getStatus().getLabel(),
                        local(r.getUpdatedAt()), local(r.getSubmittedAt()), r.getReceiptNumber(),
                        r.totalBeneficiaries(), calendar.isOpen(r.getPeriod(), today())))
                .toList();
    }

    /**
     * Open periods for which this OPT has not started a report yet and offered at least one
     * measure at some moment of the quarter (ADR-034). An OPT that declared measures during
     * the quarter but has since removed them all can still start that quarter's report.
     */
    @Transactional(readOnly = true)
    public List<OpenPeriodView> periodsToStart() {
        UUID me = currentUser.currentUserId();
        Set<ReportingPeriod> started = reports.findByOptId(me).stream()
                .map(OptQuarterlyReport::getPeriod)
                .collect(Collectors.toSet());
        return calendar.openPeriods(today()).stream()
                .filter(p -> !started.contains(p) && !offeredMeasureIdsDuring(me, p).isEmpty())
                .map(p -> new OpenPeriodView(p.code(), p.label(), calendar.deadline(p)))
                .toList();
    }

    /**
     * Creates the draft of an open period over a snapshot of the measures this OPT declares
     * to offer (ADR-034). If a report already exists for that period, returns it instead.
     *
     * @throws ReportingPeriodClosedException if the period is not open
     * @throws IllegalStateException if the OPT declares no measure yet
     */
    @Transactional
    public UUID createDraft(String periodCode) {
        ReportingPeriod period;
        try {
            period = ReportingPeriod.parse(periodCode);
        } catch (IllegalArgumentException e) {
            throw new ReportingPeriodClosedException("Periodo non valido");
        }
        UUID me = currentUser.currentUserId();
        var existing = reports.findByOptIdAndPeriod(me, period);
        if (existing.isPresent()) {
            return existing.get().getId();
        }
        if (!calendar.isOpen(period, today())) {
            throw new ReportingPeriodClosedException(
                    "Il periodo " + period.label() + " non è aperto alla compilazione");
        }
        List<OptMeasureCount> lines = offeredLines(me, period);
        if (lines.isEmpty()) {
            throw new IllegalStateException(
                    "Nessuna misura offerta in questo periodo: dichiara prima almeno una misura offerta per compilare il report");
        }
        return reports.save(OptQuarterlyReport.draft(me, period, lines, clock.instant())).getId();
    }

    @Transactional(readOnly = true)
    public OptReportDetailView get(String rawId) {
        OptQuarterlyReport report = loadOwn(rawId);
        syncWithOfferedMeasures(report);
        return toDetail(report);
    }

    /**
     * Saves the counts typed in the form; missing counts stay allowed while drafting. Within
     * the OPT window (7 days after the quarter ends, ADR-034) this also works on an already
     * submitted report: the current counts are overwritten and that is what the Banco reads.
     *
     * @throws ReportingPeriodClosedException if the window has passed
     */
    @Transactional
    public OptReportDetailView saveDraft(String rawId, Map<UUID, Integer> countsByMeasureId,
                                         Map<UUID, OptAgeCounts> agesByMeasureId) {
        OptQuarterlyReport report = loadOwn(rawId);
        requireWindowOpen(report);
        syncWithOfferedMeasures(report);
        report.updateCountsAndAges(countsByMeasureId, agesByMeasureId, clock.instant());
        return toDetail(reports.save(report));
    }

    /**
     * Sends the report to the Banco (US#143). Within the window it can be sent any number of
     * times (ADR-034): each submission overwrites the current counts, no history is kept.
     *
     * @throws ReportingPeriodClosedException if the window has passed
     */
    @Transactional
    public OptReportDetailView submit(String rawId) {
        OptQuarterlyReport report = loadOwn(rawId);
        requireWindowOpen(report);
        syncWithOfferedMeasures(report);
        report.submit(clock.instant());
        OptQuarterlyReport saved = reports.save(report);
        log.info("Report OPT inviato: optId={} reportId={} periodo={}",
                saved.getOptId(), saved.getId(), saved.getPeriod().code());
        return toDetail(saved);
    }

    /**
     * Ownership check of ADR-012: the query is filtered by the current OPT, and a report of
     * another OPT looks exactly like a missing one (404), with a WARN in the application log.
     */
    private OptQuarterlyReport loadOwn(String rawId) {
        UUID me = currentUser.currentUserId();
        UUID id;
        try {
            id = UUID.fromString(rawId);
        } catch (IllegalArgumentException | NullPointerException e) {
            log.info("Risorsa inesistente: userId={} reportId={}", me, rawId);
            throw new NotFoundException("Report non trovato");
        }
        return reports.findByIdAndOptId(id, me).orElseThrow(() -> {
            if (reports.existsById(id)) {
                log.warn("Accesso negato: userId={} reportId={}", me, id);
            } else {
                log.info("Risorsa inesistente: userId={} reportId={}", me, id);
            }
            return new NotFoundException("Report non trovato");
        });
    }

    /**
     * Measures offered by the OPT at any moment of the report's quarter, as count-less lines
     * sorted by name (their snapshot): measures declared later enter at the next
     * load/save/submit, and measures declared during the quarter but removed since —
     * even before the draft was ever opened — are included through the declaration
     * history (ADR-034).
     */
    private void syncWithOfferedMeasures(OptQuarterlyReport report) {
        report.addMissingMeasures(offeredLines(report.getOptId(), report.getPeriod()));
    }

    /** Currently offered measures plus those offered at some moment of the quarter (history). */
    private Set<UUID> offeredMeasureIdsDuring(UUID optId, ReportingPeriod period) {
        Set<UUID> ids = new HashSet<>(recipientProfiles.findOfferedMeasureIdsByUserId(optId));
        ids.addAll(recipientProfiles.findOfferedMeasureIdsDuring(
                optId, period.firstDay(), period.lastDay().plusDays(1)));
        return ids;
    }

    private List<OptMeasureCount> offeredLines(UUID optId, ReportingPeriod period) {
        Set<UUID> offeredIds = offeredMeasureIdsDuring(optId, period);
        Map<UUID, MeasureDto> measuresById = catalog.findByIds(offeredIds).stream()
                .collect(Collectors.toMap(MeasureDto::id, m -> m, (a, b) -> a));
        return offeredIds.stream()
                .map(measuresById::get)
                .filter(m -> m != null)
                .sorted(Comparator.comparing(MeasureDto::name, String.CASE_INSENSITIVE_ORDER))
                .map(m -> new OptMeasureCount(m.id(), m.name(), null))
                .toList();
    }

    /** The OPT window (ADR-034): compilation and (re-)submission close 7 days after the quarter. */
    private void requireWindowOpen(OptQuarterlyReport report) {
        if (!calendar.isOpen(report.getPeriod(), today())) {
            throw new ReportingPeriodClosedException(
                    "La scadenza per il report di " + report.getPeriod().label() + " è passata: "
                            + "non è più possibile compilarlo né inviarlo");
        }
    }

    private OptReportDetailView toDetail(OptQuarterlyReport r) {
        // Editable depends on the window, not on the status: also a submitted report can be
        // recompiled and re-sent within the window (ADR-034).
        boolean editable = calendar.isOpen(r.getPeriod(), today());
        return new OptReportDetailView(r.getId(), r.getPeriod().code(), r.getPeriod().shortLabel(),
                r.getPeriod().label(), calendar.deadline(r.getPeriod()), r.getStatus(),
                r.getStatus().getLabel(), editable, r.getLines(),
                editable ? r.draftProblems() : List.of(),
                local(r.getUpdatedAt()), local(r.getSubmittedAt()), r.getReceiptNumber());
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(DISPLAY_ZONE));
    }

    private static LocalDateTime local(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, DISPLAY_ZONE);
    }
}
