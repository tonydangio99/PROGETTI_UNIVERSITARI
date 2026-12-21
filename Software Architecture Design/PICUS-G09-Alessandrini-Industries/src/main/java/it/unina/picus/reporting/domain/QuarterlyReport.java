package it.unina.picus.reporting.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Quarterly report of an Operatore (ADR-025): one per Operatore and quarter.
 * <p>
 * While it is {@link ReportStatus#BOZZA} or {@link ReportStatus#RIFIUTATA} the sections accept incomplete
 * data, and {@link #draftProblems()} reports wrong formats and inconsistent totals without blocking the
 * save (ADR-026). {@link #submit} applies the same rules plus the required fields, and is the only way to
 * reach {@link ReportStatus#INVIATA}.
 */
public class QuarterlyReport {

    private static final DateTimeFormatter RECEIPT_TIME =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneId.of("Europe/Rome"));

    private final UUID id;
    private final UUID operatorId;
    private final ReportingPeriod period;
    private ReportStatus status;
    private PersonalData personalData;
    private Employment employment;
    private Effort effort;
    private BeneficiaryCounts beneficiaries;
    private ServiceNetwork serviceNetwork;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant submittedAt;
    private String receiptNumber;
    private String rejectionReason;
    private Instant rejectedAt;
    private Instant approvedAt;
    private final Long version;

    /** Rebuilds a report read from the database. */
    public QuarterlyReport(UUID id, UUID operatorId, ReportingPeriod period, ReportStatus status,
                           PersonalData personalData, Employment employment, Effort effort,
                           BeneficiaryCounts beneficiaries, ServiceNetwork serviceNetwork,
                           Instant createdAt, Instant updatedAt, Instant submittedAt, String receiptNumber,
                           String rejectionReason, Instant rejectedAt, Long version) {
        this(id, operatorId, period, status, personalData, employment, effort, beneficiaries, serviceNetwork,
                createdAt, updatedAt, submittedAt, receiptNumber, rejectionReason, rejectedAt, null, version);
    }

    /** Rebuilds a report read from the database including approval timestamp. */
    public QuarterlyReport(UUID id, UUID operatorId, ReportingPeriod period, ReportStatus status,
                           PersonalData personalData, Employment employment, Effort effort,
                           BeneficiaryCounts beneficiaries, ServiceNetwork serviceNetwork,
                           Instant createdAt, Instant updatedAt, Instant submittedAt, String receiptNumber,
                           String rejectionReason, Instant rejectedAt, Instant approvedAt, Long version) {
        this.id = Objects.requireNonNull(id);
        this.operatorId = Objects.requireNonNull(operatorId);
        this.period = Objects.requireNonNull(period);
        this.status = Objects.requireNonNull(status);
        this.personalData = personalData == null ? PersonalData.EMPTY : personalData;
        this.employment = employment == null ? Employment.EMPTY : employment;
        this.effort = effort == null ? Effort.EMPTY : effort;
        this.beneficiaries = beneficiaries == null ? BeneficiaryCounts.EMPTY : beneficiaries;
        this.serviceNetwork = serviceNetwork == null ? ServiceNetwork.EMPTY : serviceNetwork;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = updatedAt == null ? createdAt : updatedAt;
        this.submittedAt = submittedAt;
        this.receiptNumber = receiptNumber;
        this.rejectionReason = rejectionReason;
        this.rejectedAt = rejectedAt;
        this.approvedAt = approvedAt;
        this.version = version;
    }

    /** New draft; the application layer has already checked that the period is open (ADR-025). */
    public static QuarterlyReport draft(UUID operatorId, ReportingPeriod period, Instant now) {
        return new QuarterlyReport(UUID.randomUUID(), operatorId, period, ReportStatus.BOZZA,
                null, null, null, null, null, now, now, null, null, null, null, null, null);
    }

    // ---- Sections (ADR-026) ----

    public void updatePersonalData(PersonalData data, Instant now) {
        requireEditable();
        this.personalData = data == null ? PersonalData.EMPTY : data;
        this.updatedAt = now;
    }

    public void updateEmployment(Employment data, Instant now) {
        requireEditable();
        this.employment = data == null ? Employment.EMPTY : data;
        this.updatedAt = now;
    }

    public void updateEffort(Effort data, Instant now) {
        requireEditable();
        this.effort = data == null ? Effort.EMPTY : data;
        this.updatedAt = now;
    }

    public void updateBeneficiaries(BeneficiaryCounts data, Instant now) {
        requireEditable();
        this.beneficiaries = data == null ? BeneficiaryCounts.EMPTY : data;
        this.updatedAt = now;
    }

    public void updateServiceNetwork(ServiceNetwork data, Instant now) {
        requireEditable();
        this.serviceNetwork = data == null ? ServiceNetwork.EMPTY : data;
        this.updatedAt = now;
    }

    /**
     * Prefills the recurring sections of a new draft from the last submitted report (ADR-026):
     * personal data, employment and hourly cost, not the hours nor the counts.
     */
    public void prefillFrom(QuarterlyReport previous, Instant now) {
        requireEditable();
        this.personalData = previous.personalData;
        this.employment = previous.employment;
        this.effort = new Effort(previous.effort.hourlyCost(), null);
        this.updatedAt = now;
    }

    // ---- Lifecycle ----

    /**
     * Sends the report to the Banco (US#37) or sends it again after a rejection (US#98).
     * Idempotent: on a report already {@link ReportStatus#INVIATA} it changes nothing and keeps the
     * existing receipt, so a double click on "Invia" creates neither an error nor a duplicate.
     *
     * @throws InvalidReportException with every wrong field, leaving the report unchanged
     */
    public void submit(Instant now) {
        if (status == ReportStatus.APPROVATA) {
            throw new ReportNotEditableException();
        }
        if (status == ReportStatus.INVIATA) {
            return;
        }
        List<FieldProblem> problems = submitProblems();
        if (!problems.isEmpty()) {
            throw new InvalidReportException(problems);
        }
        this.status = ReportStatus.INVIATA;
        this.submittedAt = now;
        this.updatedAt = now;
        this.receiptNumber = period.code() + "-" + id.toString().substring(0, 8).toUpperCase()
                + "-" + RECEIPT_TIME.format(now);
    }

    /** The Banco approves a submitted report (US#116); only allowed from INVIATA. */
    public void approve(Instant now) {
        if (status != ReportStatus.INVIATA) {
            throw new IllegalStateException("Si può approvare solo una scheda in attesa di valutazione");
        }
        this.status = ReportStatus.APPROVATA;
        this.approvedAt = now;
        this.updatedAt = now;
    }

    /** The Banco rejects a submitted report with a reason (US#98); who may do it is checked by the caller. */
    public void reject(String reason, Instant now) {
        if (status != ReportStatus.INVIATA) {
            throw new IllegalStateException("Si può rifiutare solo una scheda inviata");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("La motivazione del rifiuto è obbligatoria");
        }
        this.status = ReportStatus.RIFIUTATA;
        this.rejectionReason = reason.trim();
        this.rejectedAt = now;
        this.updatedAt = now;
    }

    // ---- Rules (ADR-025), in one place for the field messages and for submit (ADR-026) ----

    /** Wrong formats and inconsistent totals; missing fields are allowed in a draft. */
    public List<FieldProblem> draftProblems() {
        List<FieldProblem> problems = new ArrayList<>();
        checkFormats(problems);
        checkConsistency(problems);
        return problems;
    }

    /** Everything that blocks {@link #submit}: missing fields, wrong formats and inconsistent totals. */
    public List<FieldProblem> submitProblems() {
        List<FieldProblem> problems = new ArrayList<>();
        checkRequired(problems);
        // A missing field already has its message: do not add a format one for the same field.
        for (FieldProblem p : draftProblems()) {
            if (problems.stream().noneMatch(q -> q.field().equals(p.field()))) {
                problems.add(p);
            }
        }
        return problems;
    }

    private void checkRequired(List<FieldProblem> problems) {
        required(problems, 1, "firstName", personalData.firstName(), "Inserisci il nome");
        required(problems, 1, "lastName", personalData.lastName(), "Inserisci il cognome");
        required(problems, 1, "birthPlace", personalData.birthPlace(), "Inserisci il luogo di nascita");
        required(problems, 1, "birthDate", personalData.birthDate(), "Inserisci la data di nascita");
        required(problems, 1, "fiscalCode", personalData.fiscalCode(), "Inserisci il codice fiscale");
        required(problems, 2, "operatorType", employment.operatorType(), "Scegli la tipologia di operatore");
        required(problems, 2, "contractType", employment.contractType(), "Scegli la tipologia contrattuale");
        required(problems, 2, "level", employment.level(), "Scegli l'area o il livello");
        required(problems, 3, "hourlyCost", effort.hourlyCost(), "Inserisci il costo orario lordo");
        required(problems, 3, "hours", effort.hours(), "Inserisci le ore prestate nel trimestre");
        BeneficiaryCounts b = beneficiaries;
        String count = "Inserisci un numero (0 se nessuno)";
        required(problems, 4, "households", b.households(), count);
        required(problems, 4, "beneficiaries", b.beneficiaries(), count);
        required(problems, 4, "women", b.women(), count);
        required(problems, 4, "men", b.men(), count);
        required(problems, 4, "under18", b.under18(), count);
        required(problems, 4, "from18to29", b.from18to29(), count);
        required(problems, 4, "from30to64", b.from30to64(), count);
        required(problems, 4, "over64", b.over64(), count);
        required(problems, 4, "withDisabilities", b.withDisabilities(), count);
        required(problems, 4, "thirdCountryNationals", b.thirdCountryNationals(), count);
        required(problems, 4, "foreignersAndMinorities", b.foreignersAndMinorities(), count);
        required(problems, 4, "homeless", b.homeless(), count);
        required(problems, 5, "householdsToPublicServices", serviceNetwork.householdsToPublicServices(), count);
        required(problems, 5, "householdsToPrivateServices", serviceNetwork.householdsToPrivateServices(), count);
    }

    private void checkFormats(List<FieldProblem> problems) {
        String fiscalCode = personalData.fiscalCode();
        if (fiscalCode != null && !FiscalCode.isValid(fiscalCode)) {
            problems.add(new FieldProblem(1, "fiscalCode",
                    "Il codice fiscale non è valido: controlla i 16 caratteri, l'ultimo è un carattere di controllo"));
        }
        LocalDate birthDate = personalData.birthDate();
        if (birthDate != null && !birthDate.isBefore(period.firstDay())) {
            problems.add(new FieldProblem(1, "birthDate", "La data di nascita non è valida"));
        }
        BigDecimal cost = effort.hourlyCost();
        if (cost != null && (cost.signum() <= 0 || cost.stripTrailingZeros().scale() > 2)) {
            problems.add(new FieldProblem(3, "hourlyCost",
                    "Il costo orario deve essere maggiore di zero, con al massimo due decimali"));
        }
        nonNegative(problems, 3, "hours", effort.hours());
        BeneficiaryCounts b = beneficiaries;
        nonNegative(problems, 4, "households", b.households());
        nonNegative(problems, 4, "beneficiaries", b.beneficiaries());
        nonNegative(problems, 4, "women", b.women());
        nonNegative(problems, 4, "men", b.men());
        nonNegative(problems, 4, "under18", b.under18());
        nonNegative(problems, 4, "from18to29", b.from18to29());
        nonNegative(problems, 4, "from30to64", b.from30to64());
        nonNegative(problems, 4, "over64", b.over64());
        nonNegative(problems, 4, "withDisabilities", b.withDisabilities());
        nonNegative(problems, 4, "thirdCountryNationals", b.thirdCountryNationals());
        nonNegative(problems, 4, "foreignersAndMinorities", b.foreignersAndMinorities());
        nonNegative(problems, 4, "homeless", b.homeless());
        nonNegative(problems, 5, "householdsToPublicServices", serviceNetwork.householdsToPublicServices());
        nonNegative(problems, 5, "householdsToPrivateServices", serviceNetwork.householdsToPrivateServices());
    }

    private void checkConsistency(List<FieldProblem> problems) {
        BeneficiaryCounts b = beneficiaries;
        Integer total = b.beneficiaries();
        if (total != null) {
            Integer byGender = b.genderTotal();
            if (byGender != null && !byGender.equals(total)) {
                problems.add(new FieldProblem(4, "genderTotal", "La somma di donne e uomini è " + byGender
                        + ", il numero di destinatari finali è " + total));
            }
            Integer byAge = b.ageTotal();
            if (byAge != null && !byAge.equals(total)) {
                problems.add(new FieldProblem(4, "ageTotal", "La somma per fascia d'età è " + byAge
                        + ", il numero di destinatari finali è " + total));
            }
            notAbove(problems, 4, "withDisabilities", b.withDisabilities(), total, "il numero di destinatari finali");
            notAbove(problems, 4, "thirdCountryNationals", b.thirdCountryNationals(), total, "il numero di destinatari finali");
            notAbove(problems, 4, "foreignersAndMinorities", b.foreignersAndMinorities(), total, "il numero di destinatari finali");
            notAbove(problems, 4, "homeless", b.homeless(), total, "il numero di destinatari finali");
        }
        Integer households = b.households();
        if (households != null) {
            notAbove(problems, 5, "householdsToPublicServices", serviceNetwork.householdsToPublicServices(),
                    households, "il numero di nuclei familiari incontrati");
            notAbove(problems, 5, "householdsToPrivateServices", serviceNetwork.householdsToPrivateServices(),
                    households, "il numero di nuclei familiari incontrati");
        }
    }

    private static void required(List<FieldProblem> problems, int section, String field, Object value, String message) {
        if (value == null) {
            problems.add(new FieldProblem(section, field, message));
        }
    }

    private static void nonNegative(List<FieldProblem> problems, int section, String field, Integer value) {
        if (value != null && value < 0) {
            problems.add(new FieldProblem(section, field, "Il numero non può essere negativo"));
        }
    }

    private static void notAbove(List<FieldProblem> problems, int section, String field,
                                 Integer value, int limit, String limitName) {
        if (value != null && value >= 0 && value > limit) {
            problems.add(new FieldProblem(section, field, "Il valore " + value + " supera " + limitName + " (" + limit + ")"));
        }
    }

    private void requireEditable() {
        if (!status.isEditable()) {
            throw new ReportNotEditableException();
        }
    }

    public UUID getId() { return id; }
    public UUID getOperatorId() { return operatorId; }
    public ReportingPeriod getPeriod() { return period; }
    public ReportStatus getStatus() { return status; }
    public PersonalData getPersonalData() { return personalData; }
    public Employment getEmployment() { return employment; }
    public Effort getEffort() { return effort; }
    public BeneficiaryCounts getBeneficiaries() { return beneficiaries; }
    public ServiceNetwork getServiceNetwork() { return serviceNetwork; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getSubmittedAt() { return submittedAt; }
    public String getReceiptNumber() { return receiptNumber; }
    public String getRejectionReason() { return rejectionReason; }
    public Instant getRejectedAt() { return rejectedAt; }
    public Instant getApprovedAt() { return approvedAt; }
    public Long getVersion() { return version; }
}
