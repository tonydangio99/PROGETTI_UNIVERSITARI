package it.unina.picus.reporting.application;

import it.unina.picus.audit.api.AuditEvent;
import it.unina.picus.audit.api.AuditLog;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.reporting.api.RejectedReportNotificationDto;
import it.unina.picus.reporting.api.RejectedReportsNotificationQueryService;
import it.unina.picus.reporting.domain.BeneficiaryCounts;
import it.unina.picus.reporting.domain.Effort;
import it.unina.picus.reporting.domain.Employment;
import it.unina.picus.reporting.domain.PersonalData;
import it.unina.picus.reporting.domain.QuarterlyReport;
import it.unina.picus.reporting.domain.QuarterlyReportRepository;
import it.unina.picus.reporting.domain.ReportStatus;
import it.unina.picus.reporting.domain.ReportingCalendar;
import it.unina.picus.reporting.domain.ReportingPeriod;
import it.unina.picus.reporting.domain.ServiceNetwork;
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
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * US#37: the Operatore fills in the quarterly report section by section and sends it to the Banco
 * (ADR-025, ADR-026). Every method works only on the reports of the current user (ADR-028).
 */
@Service
public class QuarterlyReportService implements RejectedReportsNotificationQueryService {

    private static final Logger log = LoggerFactory.getLogger(QuarterlyReportService.class);
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Europe/Rome");
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final QuarterlyReportRepository reports;
    private final CurrentUserProvider currentUser;
    private final RecipientQueryService recipientProfiles;
    private final ReportingCalendar calendar;
    private final Clock clock;
    /** ADR-029, QS#28: registro degli accessi negati e avviso dopo tentativi ripetuti. */
    private final AuditLog auditLog;

    @Autowired
    public QuarterlyReportService(QuarterlyReportRepository reports,
                                  CurrentUserProvider currentUser,
                                  RecipientQueryService recipientProfiles,
                                  @Value("${picus.reporting.deadline-days:15}") int deadlineDays,
                                  Clock clock,
                                  AuditLog auditLog) {
        this(reports, currentUser, recipientProfiles, new ReportingCalendar(deadlineDays), clock, auditLog);
    }

    /** Senza registro di audit: per i test che costruiscono il servizio a mano. */
    QuarterlyReportService(QuarterlyReportRepository reports, CurrentUserProvider currentUser,
                           RecipientQueryService recipientProfiles,
                           ReportingCalendar calendar, Clock clock) {
        this(reports, currentUser, recipientProfiles, calendar, clock, event -> { });
    }

    QuarterlyReportService(QuarterlyReportRepository reports, CurrentUserProvider currentUser,
                           RecipientQueryService recipientProfiles,
                           ReportingCalendar calendar, Clock clock, AuditLog auditLog) {
        this.auditLog = auditLog;
        this.reports = reports;
        this.currentUser = currentUser;
        this.recipientProfiles = recipientProfiles;
        this.calendar = calendar;
        this.clock = clock;
    }

    /** The Operatore's reports, most recent period first, with status and rejection reason (/schede). */
    @Transactional(readOnly = true)
    public List<ReportSummaryView> myReports() {
        return myReports(null, null, null);
    }

    /**
     * The current Operatore's reports rejected by the Banco (status RIFIUTATA, editable
     * again until resubmission): drives the dashboard card badge and the section-1
     * entry of the navbar notifications menu.
     */
    @Transactional(readOnly = true)
    public List<ReportSummaryView> listRejectedReportsForCurrentOperator() {
        return myReports(null, null, ReportStatus.RIFIUTATA);
    }

    @Transactional(readOnly = true)
    public long countRejectedReportsForCurrentOperator() {
        return listRejectedReportsForCurrentOperator().size();
    }

    /** Contratto {@code reporting.api} per il menu notifiche (ADR-003): stessa sorgente di {@link #listRejectedReportsForCurrentOperator()}. */
    @Override
    @Transactional(readOnly = true)
    public List<RejectedReportNotificationDto> rejectedReportsForCurrentOperator() {
        return listRejectedReportsForCurrentOperator().stream()
                .map(v -> new RejectedReportNotificationDto(v.id(), v.periodShortLabel(), v.updatedAt()))
                .toList();
    }

    /**
     * US#117 & US#118: filtered history of the current Operatore's reports, most recent period first.
     */
    @Transactional(readOnly = true)
    public List<ReportSummaryView> myReports(Integer year, Integer quarter, ReportStatus status) {
        return reports.findByOperatorId(currentUser.currentUserId()).stream()
                .filter(r -> year == null || r.getPeriod().year() == year)
                .filter(r -> quarter == null || r.getPeriod().quarter() == quarter)
                .filter(r -> status == null || r.getStatus() == status)
                .map(r -> new ReportSummaryView(r.getId(), r.getPeriod().code(), r.getPeriod().shortLabel(),
                        r.getPeriod().label(), r.getStatus(), r.getStatus().getLabel(),
                        local(r.getUpdatedAt()), local(r.getSubmittedAt()),
                        r.getReceiptNumber(), r.getRejectionReason()))
                .toList();
    }

    /** Distinct years present in the current Operatore's reports, sorted descending (US#118). */
    @Transactional(readOnly = true)
    public List<Integer> availableYears() {
        return reports.findByOperatorId(currentUser.currentUserId()).stream()
                .map(r -> r.getPeriod().year())
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();
    }

    /** Open periods for which the Operatore has not started a report yet. */
    @Transactional(readOnly = true)
    public List<OpenPeriodView> periodsToStart() {
        Set<ReportingPeriod> started = reports.findByOperatorId(currentUser.currentUserId()).stream()
                .map(QuarterlyReport::getPeriod)
                .collect(Collectors.toSet());
        return calendar.openPeriods(today()).stream()
                .filter(p -> !started.contains(p))
                .map(p -> new OpenPeriodView(p.code(), p.label(), calendar.deadline(p)))
                .toList();
    }

    /**
     * Creates the draft of an open period (ADR-026): section 1 (personal data) is prefilled
     * from the Operatore's profile, and employment and hourly cost from the last submitted
     * report when there is one. If the Operatore already has a report for that period,
     * returns it instead of creating a second one.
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
        var existing = reports.findByOperatorIdAndPeriod(me, period);
        if (existing.isPresent()) {
            return existing.get().getId();
        }
        if (!calendar.isOpen(period, today())) {
            throw new ReportingPeriodClosedException("Il periodo " + period.label() + " non è aperto alla compilazione");
        }
        Instant now = clock.instant();
        QuarterlyReport draft = QuarterlyReport.draft(me, period, now);
        var previous = reports.findByOperatorId(me).stream()
                .filter(r -> r.getSubmittedAt() != null && r.getPeriod().compareTo(period) < 0)
                .max(Comparator.comparing(QuarterlyReport::getPeriod));
        previous.ifPresent(prev -> draft.prefillFrom(prev, now));
        if (previous.isEmpty()) {
            // First quarter (ADR-026): section 1 copies the Operatore's profile data.
            recipientProfiles.findPersonalDataByUserId(me).ifPresent(profile ->
                    draft.updatePersonalData(new PersonalData(
                            profile.firstName(), profile.lastName(), profile.birthPlace(),
                            profile.birthDate(), profile.taxCode()), now));
        }
        return reports.save(draft).getId();
    }

    @Transactional(readOnly = true)
    public ReportDetailView get(String rawId) {
        return toDetail(loadOwn(rawId));
    }

    @Transactional
    public ReportDetailView savePersonalData(String rawId, PersonalData data) {
        return update(rawId, r -> r.updatePersonalData(data, clock.instant()));
    }

    @Transactional
    public ReportDetailView saveEmployment(String rawId, Employment data) {
        return update(rawId, r -> r.updateEmployment(data, clock.instant()));
    }

    @Transactional
    public ReportDetailView saveEffort(String rawId, Effort data) {
        return update(rawId, r -> r.updateEffort(data, clock.instant()));
    }

    @Transactional
    public ReportDetailView saveBeneficiaries(String rawId, BeneficiaryCounts data) {
        return update(rawId, r -> r.updateBeneficiaries(data, clock.instant()));
    }

    @Transactional
    public ReportDetailView saveServiceNetwork(String rawId, ServiceNetwork data) {
        return update(rawId, r -> r.updateServiceNetwork(data, clock.instant()));
    }

    /**
     * Sends the report (US#37) or sends it again after a rejection (US#98). Idempotent (ADR-025).
     * A draft can be compiled in every open period, but sent for the first time only after the
     * quarter has ended and within {@code deadlineDays} days from its end; a rejected report
     * can instead be sent again also later.
     *
     * @throws it.unina.picus.reporting.domain.InvalidReportException if a field is missing or wrong
     * @throws ReportingPeriodClosedException if the submission window has not opened yet or has passed
     */
    @Transactional
    public ReportDetailView submit(String rawId) {
        QuarterlyReport report = loadOwn(rawId);
        if (report.getStatus() == ReportStatus.BOZZA && !calendar.isSubmittable(report.getPeriod(), today())) {
            LocalDate start = calendar.submissionStart(report.getPeriod());
            LocalDate deadline = calendar.deadline(report.getPeriod());
            if (today().isBefore(start)) {
                throw new ReportingPeriodClosedException("La scheda di " + report.getPeriod().label()
                        + " potrà essere inviata dal " + start.format(DAY_FMT)
                        + " al " + deadline.format(DAY_FMT));
            }
            throw new ReportingPeriodClosedException("La scadenza per l'invio della scheda di "
                    + report.getPeriod().label() + " è passata");
        }
        if (report.getStatus() == ReportStatus.INVIATA) {
            return toDetail(report);
        }
        report.submit(clock.instant());
        QuarterlyReport saved = reports.save(report);
        log.info("Scheda inviata: operatorId={} reportId={} periodo={}", saved.getOperatorId(), saved.getId(),
                saved.getPeriod().code());
        return toDetail(saved);
    }

    private ReportDetailView update(String rawId, Consumer<QuarterlyReport> change) {
        QuarterlyReport report = loadOwn(rawId);
        change.accept(report);
        return toDetail(reports.save(report));
    }

    /**
     * Ownership check of ADR-012 and ADR-028: the query is filtered by the current user, and a report of
     * another Operatore looks exactly like a missing one (404), with a WARN in the application log.
     */
    private QuarterlyReport loadOwn(String rawId) {
        UUID me = currentUser.currentUserId();
        UUID id;
        try {
            id = UUID.fromString(rawId);
        } catch (IllegalArgumentException | NullPointerException e) {
            log.info("Risorsa inesistente: userId={} reportId={}", me, rawId);
            throw new NotFoundException("Scheda non trovata");
        }
        return reports.findByIdAndOperatorId(id, me).orElseThrow(() -> {
            if (reports.existsById(id)) {
                log.warn("Accesso negato: userId={} reportId={}", me, id);
                auditLog.record(AuditEvent.accessDenied(me, "QUARTERLY_REPORT", id));
            } else {
                log.info("Risorsa inesistente: userId={} reportId={}", me, id);
            }
            return new NotFoundException("Scheda non trovata");
        });
    }

    private ReportDetailView toDetail(QuarterlyReport r) {
        boolean editable = r.getStatus().isEditable();
        return new ReportDetailView(r.getId(), r.getPeriod().code(), r.getPeriod().shortLabel(), r.getPeriod().label(),
                calendar.deadline(r.getPeriod()), r.getStatus(), r.getStatus().getLabel(), editable,
                r.getPersonalData(), r.getEmployment(), r.getEffort(), r.getBeneficiaries(), r.getServiceNetwork(),
                editable ? r.draftProblems() : List.of(),
                editable ? r.submitProblems() : List.of(),
                local(r.getUpdatedAt()), local(r.getSubmittedAt()), r.getReceiptNumber(), r.getRejectionReason(),
                local(r.getApprovedAt()));
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(DISPLAY_ZONE));
    }

    private static LocalDateTime local(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, DISPLAY_ZONE);
    }
}
