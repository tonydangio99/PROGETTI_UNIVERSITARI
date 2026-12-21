package it.unina.picus.reporting.application;

import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.reporting.api.PendingReviewReportNotificationDto;
import it.unina.picus.reporting.api.ReportsAwaitingReviewNotificationQueryService;
import it.unina.picus.reporting.domain.QuarterlyReport;
import it.unina.picus.reporting.domain.QuarterlyReportRepository;
import it.unina.picus.reporting.domain.ReportStatus;
import it.unina.picus.reporting.domain.ReportingPeriod;
import it.unina.picus.reporting.domain.SubmittedReportHeader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Banco use cases for quarterly reports: consultation, filtering, approval and rejection
 * (US#91, US#116, US#98, ADR-025, ADR-028).
 * Depends only on {@link RecipientQueryService} from {@code organizations.api} (ADR-003).
 */
@Service
public class BancoReportingService implements ReportsAwaitingReviewNotificationQueryService {

    private static final Logger log = LoggerFactory.getLogger(BancoReportingService.class);
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Europe/Rome");

    private final QuarterlyReportRepository reports;
    private final RecipientQueryService recipients;
    private final Clock clock;

    @Autowired
    public BancoReportingService(QuarterlyReportRepository reports, RecipientQueryService recipients) {
        this(reports, recipients, Clock.system(DISPLAY_ZONE));
    }

    BancoReportingService(QuarterlyReportRepository reports, RecipientQueryService recipients, Clock clock) {
        this.reports = reports;
        this.recipients = recipients;
        this.clock = clock;
    }

    /**
     * US#91: lists non-draft reports optionally filtered by period code and/or operator id,
     * without decrypting any personal or hourly-cost fields (ADR-027, ADR-028, QS#33).
     */
    @Transactional(readOnly = true)
    public List<BancoReportSummaryView> listSubmitted(String rawPeriodCode, String rawOperatorId) {
        ReportingPeriod period = null;
        if (rawPeriodCode != null && !rawPeriodCode.isBlank()) {
            try {
                period = ReportingPeriod.parse(rawPeriodCode);
            } catch (IllegalArgumentException invalidPeriod) {
                return List.of();
            }
        }
        UUID operatorId = null;
        if (rawOperatorId != null && !rawOperatorId.isBlank()) {
            try {
                operatorId = UUID.fromString(rawOperatorId.trim());
            } catch (IllegalArgumentException invalidUuid) {
                return List.of();
            }
        }

        List<SubmittedReportHeader> headers = reports.findSubmittedHeaders(period, operatorId);
        if (headers.isEmpty()) {
            return List.of();
        }
        List<SubmittedReportHeader> visibleHeaders = visibleToBanco(headers);
        if (visibleHeaders.isEmpty()) {
            return List.of();
        }
        return toSummaryViews(visibleHeaders);
    }

    /** The awaiting-review reports of {@link #countReportsAwaitingBancoReview()}, itemized. */
    @Transactional(readOnly = true)
    public List<BancoReportSummaryView> listReportsAwaitingBancoReview() {
        return toSummaryViews(visibleToBanco(reports.findSubmittedHeaders(null, null)).stream()
                .filter(h -> h.status() == ReportStatus.INVIATA)
                .toList());
    }

    /** Contratto {@code reporting.api} per il menu notifiche (ADR-003): stessa sorgente di {@link #listReportsAwaitingBancoReview()}. */
    @Override
    @Transactional(readOnly = true)
    public List<PendingReviewReportNotificationDto> reportsAwaitingBancoReview() {
        return listReportsAwaitingBancoReview().stream()
                .map(v -> new PendingReviewReportNotificationDto(
                        v.id(), v.operatorName(), v.periodShortLabel(), v.submittedAt()))
                .toList();
    }

    private List<BancoReportSummaryView> toSummaryViews(List<SubmittedReportHeader> visibleHeaders) {
        if (visibleHeaders.isEmpty()) {
            return List.of();
        }
        Set<UUID> operatorIds = visibleHeaders.stream().map(SubmittedReportHeader::operatorId).collect(Collectors.toSet());
        Map<UUID, String> names = recipients.findDisplayNamesByIds(operatorIds);

        return visibleHeaders.stream()
                .map(h -> new BancoReportSummaryView(
                        h.id(),
                        h.operatorId(),
                        names.getOrDefault(h.operatorId(), "Operatore non disponibile"),
                        h.period().code(),
                        h.period().shortLabel(),
                        h.period().label(),
                        h.status(),
                        h.status().getLabel(),
                        local(h.submittedAt()),
                        h.households(),
                        h.beneficiaries(),
                        h.rejectionReason()))
                .toList();
    }

    /**
     * Reports received from Operatori and still awaiting the Banco's evaluation
     * (status INVIATA): drives the dashboard card badge and the navbar bell total.
     */
    @Transactional(readOnly = true)
    public long countReportsAwaitingBancoReview() {
        return visibleToBanco(reports.findSubmittedHeaders(null, null)).stream()
                .filter(h -> h.status() == ReportStatus.INVIATA)
                .count();
    }

    // US#117 AC1: an ESTERNO_OPT operator is not held to quarterly reporting towards
    // the Banco, so their reports never appear in the Banco history or its counts.
    private List<SubmittedReportHeader> visibleToBanco(List<SubmittedReportHeader> headers) {
        if (headers.isEmpty()) {
            return headers;
        }
        Set<UUID> headerOperatorIds = headers.stream().map(SubmittedReportHeader::operatorId).collect(Collectors.toSet());
        Set<UUID> esternoOptIds = recipients.findByIds(headerOperatorIds).stream()
                .filter(r -> r.operatorCategory() == OperatorCategory.ESTERNO_OPT)
                .map(RecipientDto::id)
                .collect(Collectors.toSet());
        return headers.stream()
                .filter(h -> !esternoOptIds.contains(h.operatorId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OperatorOptionView> availableOperators() {
        return recipients.findAllActive().stream()
                .filter(r -> r.type() == RecipientType.OPERATORE)
                // US#117 AC1: only Banco-funded operators (IBAN-required categories) report to the Banco.
                .filter(r -> r.operatorCategory() != null && r.operatorCategory().requiresIban())
                .sorted(Comparator.comparing(RecipientDto::displayName, String.CASE_INSENSITIVE_ORDER))
                .map(r -> new OperatorOptionView(r.id(), r.displayName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PeriodOptionView> availablePeriods() {
        return reports.findSubmittedHeaders(null, null).stream()
                .map(SubmittedReportHeader::period)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .map(p -> new PeriodOptionView(p.code(), p.shortLabel(), p.label()))
                .toList();
    }

    /**
     * Loads the full report detail for the Banco, decrypting personal and salary fields (ADR-027, ADR-028).
     * Drafts (BOZZA) are treated as not found (404).
     */
    @Transactional(readOnly = true)
    public BancoReportDetailView getDetail(String rawId) {
        QuarterlyReport r = loadVisibleReport(rawId);
        String operatorName = recipients.findDisplayNamesByIds(Set.of(r.getOperatorId()))
                .getOrDefault(r.getOperatorId(), "Operatore");
        ReportDetailView detail = new ReportDetailView(
                r.getId(), r.getPeriod().code(), r.getPeriod().shortLabel(), r.getPeriod().label(),
                null, r.getStatus(), r.getStatus().getLabel(), false,
                r.getPersonalData(), r.getEmployment(), r.getEffort(), r.getBeneficiaries(), r.getServiceNetwork(),
                List.of(), List.of(),
                local(r.getUpdatedAt()), local(r.getSubmittedAt()), r.getReceiptNumber(), r.getRejectionReason(),
                local(r.getApprovedAt()));
        return new BancoReportDetailView(r.getOperatorId(), operatorName, detail);
    }

    /**
     * US#116: approves a report in INVIATA state (INVIATA -> APPROVATA); the report becomes final.
     */
    @Transactional
    public void approve(String rawId) {
        QuarterlyReport report = loadVisibleReport(rawId);
        report.approve(clock.instant());
        QuarterlyReport saved = reports.save(report);
        log.info("Scheda approvata dal Banco: reportId={} operatorId={} periodo={}",
                saved.getId(), saved.getOperatorId(), saved.getPeriod().code());
    }

    /**
     * US#98: rejects a report in INVIATA state with a mandatory reason, making it editable again by the Operatore.
     */
    @Transactional
    public void reject(String rawId, String reason) {
        QuarterlyReport report = loadVisibleReport(rawId);
        report.reject(reason, clock.instant());
        QuarterlyReport saved = reports.save(report);
        log.info("Scheda rifiutata dal Banco: reportId={} operatorId={} periodo={}",
                saved.getId(), saved.getOperatorId(), saved.getPeriod().code());
    }

    private QuarterlyReport loadVisibleReport(String rawId) {
        UUID id;
        try {
            id = UUID.fromString(rawId);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new NotFoundException("Scheda non trovata");
        }
        return reports.findById(id)
                .filter(r -> r.getStatus() != ReportStatus.BOZZA)
                .orElseThrow(() -> new NotFoundException("Scheda non trovata"));
    }

    private static LocalDateTime local(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, DISPLAY_ZONE);
    }
}
