package it.unina.picus.reporting.application;

import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.reporting.domain.OptMeasureCount;
import it.unina.picus.reporting.domain.OptQuarterlyReport;
import it.unina.picus.reporting.domain.OptQuarterlyReportRepository;
import it.unina.picus.reporting.domain.OptReportStatus;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * US#146: the Banco consults the OPT quarterly reports (ADR-034) — list filtered by period
 * and OPT, per-measure totals of the selected quarter and submission completeness.
 * Drafts are private to the OPT and never appear here.
 */
@Service
public class BancoOptReportService {

    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Europe/Rome");

    private final OptQuarterlyReportRepository reports;
    private final RecipientQueryService recipients;

    public BancoOptReportService(OptQuarterlyReportRepository reports, RecipientQueryService recipients) {
        this.reports = reports;
        this.recipients = recipients;
    }

    /**
     * Submitted reports of the selected quarter (the most recent one with reports when no
     * period is requested), optionally restricted to one OPT, with the per-measure totals
     * of the same selection and the completeness counters of the quarter.
     */
    @Transactional(readOnly = true)
    public BancoOptReportsView listReports(String rawPeriodCode, String rawOptId) {
        List<OptQuarterlyReport> submitted = reports.findAllSubmitted();
        ReportingPeriod period = resolvePeriod(rawPeriodCode, submitted);
        UUID optFilter = parseOptId(rawOptId);

        boolean invalidFilter = (rawPeriodCode != null && !rawPeriodCode.isBlank() && period == null)
                || (rawOptId != null && !rawOptId.isBlank() && optFilter == null);
        List<OptQuarterlyReport> inPeriod = period == null ? List.of()
                : submitted.stream().filter(r -> r.getPeriod().equals(period)).toList();
        List<OptQuarterlyReport> filtered = invalidFilter ? List.of()
                : inPeriod.stream().filter(r -> optFilter == null || r.getOptId().equals(optFilter)).toList();

        Set<UUID> optIds = filtered.stream().map(OptQuarterlyReport::getOptId).collect(Collectors.toSet());
        Map<UUID, String> names = recipients.findDisplayNamesByIds(optIds);

        List<BancoOptReportSummaryView> rows = filtered.stream()
                .sorted(Comparator.comparing(OptQuarterlyReport::getSubmittedAt,
                                Comparator.nullsLast(Instant::compareTo)).reversed())
                .map(r -> new BancoOptReportSummaryView(r.getId(), r.getOptId(),
                        names.getOrDefault(r.getOptId(), "OPT non disponibile"),
                        r.getPeriod().code(), r.getPeriod().shortLabel(), r.getPeriod().label(),
                        local(r.getSubmittedAt()), r.totalBeneficiaries()))
                .toList();

        Map<UUID, OptMeasureTotalView> totalsByMeasure = new LinkedHashMap<>();
        for (OptQuarterlyReport report : filtered) {
            for (OptMeasureCount line : report.getLines()) {
                totalsByMeasure.merge(line.measureId(),
                        new OptMeasureTotalView(line.measureId(), line.measureName(), line.beneficiaries()),
                        (a, b) -> new OptMeasureTotalView(a.measureId(), a.measureName(),
                                a.total() + b.total()));
            }
        }
        List<OptMeasureTotalView> measureTotals = totalsByMeasure.values().stream()
                .sorted(Comparator.comparing(OptMeasureTotalView::measureName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        Set<UUID> sentOptIds = inPeriod.stream().map(OptQuarterlyReport::getOptId).collect(Collectors.toSet());
        List<RecipientDto> activeOptDtos = activeOpts();
        List<OptOptionView> missingOpts = period == null ? List.of()
                : activeOptDtos.stream()
                        .filter(o -> !sentOptIds.contains(o.id()))
                        .map(o -> new OptOptionView(o.id(), o.displayName()))
                        .toList();
        int totalOptCount = activeOptDtos.size();
        String selectedOptName = optFilter == null ? ""
                : activeOptDtos.stream().filter(o -> o.id().equals(optFilter))
                        .map(RecipientDto::displayName).findFirst()
                        .orElseGet(() -> names.getOrDefault(optFilter, ""));

        return new BancoOptReportsView(rows, measureTotals, availablePeriods(submitted), availableOpts(),
                period == null ? "" : period.code(),
                period == null ? "" : period.label(),
                optFilter == null ? "" : optFilter.toString(),
                selectedOptName,
                sentOptIds.size(), totalOptCount, missingOpts.size(), missingOpts);
    }

    /** Detail of one submitted report; drafts and missing ids give the same 404. */
    @Transactional(readOnly = true)
    public BancoOptReportDetailView getDetail(String rawId) {
        UUID id;
        try {
            id = UUID.fromString(rawId);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new NotFoundException("Report non trovato");
        }
        OptQuarterlyReport report = reports.findById(id)
                .filter(r -> r.getStatus() == OptReportStatus.INVIATA)
                .orElseThrow(() -> new NotFoundException("Report non trovato"));
        Map<UUID, String> names = recipients.findDisplayNamesByIds(Set.of(report.getOptId()));
        return new BancoOptReportDetailView(report.getId(), report.getOptId(),
                names.getOrDefault(report.getOptId(), "OPT non disponibile"),
                report.getPeriod().code(), report.getPeriod().shortLabel(), report.getPeriod().label(),
                local(report.getSubmittedAt()), report.getReceiptNumber(), report.getLines(),
                report.totalBeneficiaries());
    }

    /** Active OPTs only, sorted by name: the filter options and the completeness denominator. */
    private List<RecipientDto> activeOpts() {
        return recipients.findAllActive().stream()
                .filter(r -> r.type() == RecipientType.OPT)
                .sorted(Comparator.comparing(RecipientDto::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private List<PeriodOptionView> availablePeriods(List<OptQuarterlyReport> submitted) {
        return submitted.stream()
                .map(OptQuarterlyReport::getPeriod)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .map(p -> new PeriodOptionView(p.code(), p.shortLabel(), p.label()))
                .toList();
    }

    private List<OptOptionView> availableOpts() {
        return activeOpts().stream().map(o -> new OptOptionView(o.id(), o.displayName())).toList();
    }

    /** The requested period if valid, otherwise the most recent period with submitted reports. */
    private static ReportingPeriod resolvePeriod(String rawPeriodCode, List<OptQuarterlyReport> submitted) {
        if (rawPeriodCode != null && !rawPeriodCode.isBlank()) {
            try {
                return ReportingPeriod.parse(rawPeriodCode);
            } catch (IllegalArgumentException invalidPeriod) {
                return null;
            }
        }
        return submitted.stream().map(OptQuarterlyReport::getPeriod).max(Comparator.naturalOrder()).orElse(null);
    }

    private static UUID parseOptId(String rawOptId) {
        if (rawOptId == null || rawOptId.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(rawOptId.trim());
        } catch (IllegalArgumentException invalidId) {
            return null;
        }
    }

    private static LocalDateTime local(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, DISPLAY_ZONE);
    }
}
