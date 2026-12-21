package it.unina.picus.reporting.domain;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Quarterly aggregate report of an OPT (US#143, ADR-034): one per OPT and quarter, with the
 * total number of people assisted for each measure the OPT declares to offer. It contains
 * only counts — no personal data of the recipients and no personal data of the OPT staff —
 * unlike the Operatore's quarterly report (ADR-025), which stays in the same module but is
 * a separate aggregate with its own lifecycle.
 * <p>
 * While {@link OptReportStatus#BOZZA} the counts may be missing; {@link #submit} requires
 * every measure to have a count (0 allowed). Within the compilation window (enforced by the
 * application layer with the OPT calendar of ADR-034) a submitted report can be recompiled
 * and sent again any number of times: the counts are overwritten in place, no sending history
 * is kept, and the Banco always reads the current row. The receipt number is issued at the
 * first submission and kept; {@code submittedAt} is the time of the last submission.
 */
public class OptQuarterlyReport {

    private static final DateTimeFormatter RECEIPT_TIME =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneId.of("Europe/Rome"));

    private final UUID id;
    private final UUID optId;
    private final ReportingPeriod period;
    private OptReportStatus status;
    private final List<OptMeasureCount> lines;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant submittedAt;
    private String receiptNumber;
    private final Long version;

    /** Rebuilds a report read from the database. */
    public OptQuarterlyReport(UUID id, UUID optId, ReportingPeriod period, OptReportStatus status,
                              List<OptMeasureCount> lines, Instant createdAt, Instant updatedAt,
                              Instant submittedAt, String receiptNumber, Long version) {
        this.id = Objects.requireNonNull(id);
        this.optId = Objects.requireNonNull(optId);
        this.period = Objects.requireNonNull(period);
        this.status = Objects.requireNonNull(status);
        this.lines = new ArrayList<>(lines == null ? List.of() : lines);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = updatedAt == null ? createdAt : updatedAt;
        this.submittedAt = submittedAt;
        this.receiptNumber = receiptNumber;
        this.version = version;
    }

    /**
     * New draft over the given snapshot of offered measures; the application layer has already
     * checked that the period is open and that the OPT declares at least one measure (ADR-034).
     */
    public static OptQuarterlyReport draft(UUID optId, ReportingPeriod period,
                                           List<OptMeasureCount> lines, Instant now) {
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("Dichiarare almeno una misura offerta per compilare il report");
        }
        return new OptQuarterlyReport(UUID.randomUUID(), optId, period, OptReportStatus.BOZZA,
                lines, now, now, null, null, null);
    }

    /**
     * Adds a row (still without a count) for every measure the OPT now declares but that is
     * not in the report yet (ADR-034); rows of measures no longer declared stay, so their
     * count can be closed with 0. Lines are kept sorted by measure name.
     */
    public void addMissingMeasures(List<OptMeasureCount> currentlyOffered) {
        if (currentlyOffered == null || currentlyOffered.isEmpty()) {
            return;
        }
        Set<UUID> present = new HashSet<>();
        for (OptMeasureCount line : lines) {
            present.add(line.measureId());
        }
        for (OptMeasureCount offered : currentlyOffered) {
            if (!present.contains(offered.measureId())) {
                lines.add(new OptMeasureCount(offered.measureId(), offered.measureName(), null));
            }
        }
        lines.sort(Comparator.comparing(OptMeasureCount::measureName, String.CASE_INSENSITIVE_ORDER));
    }

    /**
     * Applies the counts typed in the form, overwriting the current ones (also after a
     * submission, within the window checked by the application layer); measures not in the
     * snapshot are ignored. No previous values are retained.
     */
    public void updateCounts(Map<UUID, Integer> countsByMeasureId, Instant now) {
        applyCounts(countsByMeasureId, null, now);
    }

    /**
     * Like {@link #updateCounts}, but also overwrites the optional age subdivision of each
     * line (an absent or empty subdivision clears any previously typed one).
     */
    public void updateCountsAndAges(Map<UUID, Integer> countsByMeasureId,
                                    Map<UUID, OptAgeCounts> agesByMeasureId, Instant now) {
        applyCounts(countsByMeasureId, agesByMeasureId, now);
    }

    private void applyCounts(Map<UUID, Integer> countsByMeasureId,
                             Map<UUID, OptAgeCounts> agesByMeasureId, Instant now) {
        for (int i = 0; i < lines.size(); i++) {
            UUID measureId = lines.get(i).measureId();
            OptMeasureCount line = lines.get(i);
            boolean changed = false;
            if (countsByMeasureId != null && countsByMeasureId.containsKey(measureId)) {
                line = line.withBeneficiaries(countsByMeasureId.get(measureId));
                changed = true;
            }
            if (agesByMeasureId != null && agesByMeasureId.containsKey(measureId)) {
                line = line.withAges(agesByMeasureId.get(measureId));
                changed = true;
            }
            if (changed) {
                lines.set(i, line);
            }
        }
        this.updatedAt = now;
    }

    /**
     * Sends the current counts to the Banco. Re-sending an already submitted report (within
     * the window) refreshes {@code submittedAt} and keeps the first receipt, so a repeated
     * submission is just an update of the current values.
     *
     * @throws InvalidReportException with every missing or wrong count, leaving the report unchanged
     */
    public void submit(Instant now) {
        List<FieldProblem> problems = submitProblems();
        if (!problems.isEmpty()) {
            throw new InvalidReportException(problems);
        }
        this.status = OptReportStatus.INVIATA;
        this.submittedAt = now;
        this.updatedAt = now;
        if (this.receiptNumber == null) {
            this.receiptNumber = period.code() + "-" + id.toString().substring(0, 8).toUpperCase()
                    + "-" + RECEIPT_TIME.format(now);
        }
    }

    /** Wrong counts in a draft; missing counts are allowed while drafting. */
    public List<FieldProblem> draftProblems() {
        List<FieldProblem> problems = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            OptMeasureCount line = lines.get(i);
            if (line.beneficiaries() != null && line.beneficiaries() < 0) {
                problems.add(new FieldProblem(1, field(i), "Il numero non può essere negativo"));
            }
            OptAgeCounts ages = line.ages();
            checkAgeBands(problems, i, ages, false);
        }
        return problems;
    }

    /**
     * Everything that blocks {@link #submit}: a count is required for every measure (0 allowed).
     * The age subdivision is optional as a whole, but once started every band is required and
     * the bands must add up to the measure total (ADR-034).
     */
    public List<FieldProblem> submitProblems() {
        List<FieldProblem> problems = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            OptMeasureCount line = lines.get(i);
            Integer count = line.beneficiaries();
            if (count == null) {
                problems.add(new FieldProblem(1, field(i),
                        "Inserisci il numero di persone assistite per questa misura (0 se nessuna)"));
            } else if (count < 0) {
                problems.add(new FieldProblem(1, field(i), "Il numero non può essere negativo"));
            }
            OptAgeCounts ages = line.ages();
            if (ages.anyPresent()) {
                checkAgeBands(problems, i, ages, true);
                if (ages.isComplete() && count != null && count >= 0
                        && ages.under18() >= 0 && ages.from18to29() >= 0
                        && ages.from30to64() >= 0 && ages.over64() >= 0
                        && !ages.ageTotal().equals(count)) {
                    problems.add(new FieldProblem(1, field(i),
                            "La somma delle fasce d'età deve coincidere con il totale di questa misura"));
                }
            }
        }
        return problems;
    }

    private static void checkAgeBands(List<FieldProblem> problems, int lineIndex, OptAgeCounts ages,
                                      boolean missingIsProblem) {
        checkAgeBand(problems, lineIndex, "under18", ages.under18(), missingIsProblem);
        checkAgeBand(problems, lineIndex, "from18to29", ages.from18to29(), missingIsProblem);
        checkAgeBand(problems, lineIndex, "from30to64", ages.from30to64(), missingIsProblem);
        checkAgeBand(problems, lineIndex, "over64", ages.over64(), missingIsProblem);
    }

    private static void checkAgeBand(List<FieldProblem> problems, int lineIndex, String band,
                                     Integer value, boolean missingIsProblem) {
        if (value == null) {
            if (missingIsProblem) {
                problems.add(new FieldProblem(1, field(lineIndex, band),
                        "Inserisci il conteggio per questa fascia d'età (0 se nessuna), "
                                + "oppure lascia vuota tutta la suddivisione"));
            }
        } else if (value < 0) {
            problems.add(new FieldProblem(1, field(lineIndex, band), "Il numero non può essere negativo"));
        }
    }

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

    private static String field(int lineIndex) {
        return field(lineIndex, "beneficiaries");
    }

    private static String field(int lineIndex, String property) {
        return "lines[" + lineIndex + "]." + property;
    }

    public UUID getId() { return id; }
    public UUID getOptId() { return optId; }
    public ReportingPeriod getPeriod() { return period; }
    public OptReportStatus getStatus() { return status; }
    public List<OptMeasureCount> getLines() { return List.copyOf(lines); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getSubmittedAt() { return submittedAt; }
    public String getReceiptNumber() { return receiptNumber; }
    public Long getVersion() { return version; }
}
