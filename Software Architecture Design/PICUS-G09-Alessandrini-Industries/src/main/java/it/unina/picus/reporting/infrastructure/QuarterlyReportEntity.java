package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.ContractType;
import it.unina.picus.reporting.domain.OperatorLevel;
import it.unina.picus.reporting.domain.OperatorType;
import it.unina.picus.reporting.domain.ReportStatus;
import it.unina.picus.shared.crypto.EncryptedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/**
 * Row of {@code quarterly_reports} (ADR-025). Personal data and hourly cost are encrypted as text
 * (ADR-027): numbers and dates are converted to strings by {@link JpaQuarterlyReportRepository}.
 */
@Entity
@Table(name = "quarterly_reports",
        uniqueConstraints = @UniqueConstraint(name = "uk_quarterly_reports_operator_period",
                columnNames = {"operator_id", "period_year", "period_quarter"}))
class QuarterlyReportEntity {

    @Id
    private UUID id;

    @Column(name = "operator_id", nullable = false)
    private UUID operatorId;

    @Column(name = "period_year", nullable = false)
    private int periodYear;

    @Column(name = "period_quarter", nullable = false)
    private int periodQuarter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportStatus status;

    // Section 1, encrypted (ADR-027)
    @Convert(converter = EncryptedStringConverter.class) @Column(length = 512) private String firstName;
    @Convert(converter = EncryptedStringConverter.class) @Column(length = 512) private String lastName;
    @Convert(converter = EncryptedStringConverter.class) @Column(length = 512) private String birthPlace;
    @Convert(converter = EncryptedStringConverter.class) @Column(length = 512) private String birthDate;
    @Convert(converter = EncryptedStringConverter.class) @Column(length = 512) private String fiscalCode;

    // Section 2
    @Enumerated(EnumType.STRING) @Column(length = 40) private OperatorType operatorType;
    @Enumerated(EnumType.STRING) @Column(length = 40) private ContractType contractType;
    @Enumerated(EnumType.STRING) @Column(name = "operator_level", length = 10) private OperatorLevel level;

    // Section 3
    @Convert(converter = EncryptedStringConverter.class) @Column(length = 512) private String hourlyCost;
    private Integer hours;

    // Section 4
    private Integer households;
    private Integer beneficiaries;
    private Integer women;
    private Integer men;
    private Integer under18;
    private Integer from18to29;
    private Integer from30to64;
    private Integer over64;
    private Integer withDisabilities;
    private Integer thirdCountryNationals;
    private Integer foreignersAndMinorities;
    private Integer homeless;

    // Section 5
    private Integer householdsToPublicServices;
    private Integer householdsToPrivateServices;

    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;
    private Instant submittedAt;
    @Column(length = 64)
    private String receiptNumber;
    @Column(length = 2000)
    private String rejectionReason;
    private Instant rejectedAt;
    private Instant approvedAt;

    @Version
    private Long version;

    protected QuarterlyReportEntity() {
    }

    // Package-private accessors used only by JpaQuarterlyReportRepository.
    UUID getId() { return id; }
    void setId(UUID id) { this.id = id; }
    UUID getOperatorId() { return operatorId; }
    void setOperatorId(UUID operatorId) { this.operatorId = operatorId; }
    int getPeriodYear() { return periodYear; }
    void setPeriodYear(int periodYear) { this.periodYear = periodYear; }
    int getPeriodQuarter() { return periodQuarter; }
    void setPeriodQuarter(int periodQuarter) { this.periodQuarter = periodQuarter; }
    ReportStatus getStatus() { return status; }
    void setStatus(ReportStatus status) { this.status = status; }
    String getFirstName() { return firstName; }
    void setFirstName(String firstName) { this.firstName = firstName; }
    String getLastName() { return lastName; }
    void setLastName(String lastName) { this.lastName = lastName; }
    String getBirthPlace() { return birthPlace; }
    void setBirthPlace(String birthPlace) { this.birthPlace = birthPlace; }
    String getBirthDate() { return birthDate; }
    void setBirthDate(String birthDate) { this.birthDate = birthDate; }
    String getFiscalCode() { return fiscalCode; }
    void setFiscalCode(String fiscalCode) { this.fiscalCode = fiscalCode; }
    OperatorType getOperatorType() { return operatorType; }
    void setOperatorType(OperatorType operatorType) { this.operatorType = operatorType; }
    ContractType getContractType() { return contractType; }
    void setContractType(ContractType contractType) { this.contractType = contractType; }
    OperatorLevel getLevel() { return level; }
    void setLevel(OperatorLevel level) { this.level = level; }
    String getHourlyCost() { return hourlyCost; }
    void setHourlyCost(String hourlyCost) { this.hourlyCost = hourlyCost; }
    Integer getHours() { return hours; }
    void setHours(Integer hours) { this.hours = hours; }
    Integer getHouseholds() { return households; }
    void setHouseholds(Integer households) { this.households = households; }
    Integer getBeneficiaries() { return beneficiaries; }
    void setBeneficiaries(Integer beneficiaries) { this.beneficiaries = beneficiaries; }
    Integer getWomen() { return women; }
    void setWomen(Integer women) { this.women = women; }
    Integer getMen() { return men; }
    void setMen(Integer men) { this.men = men; }
    Integer getUnder18() { return under18; }
    void setUnder18(Integer under18) { this.under18 = under18; }
    Integer getFrom18to29() { return from18to29; }
    void setFrom18to29(Integer from18to29) { this.from18to29 = from18to29; }
    Integer getFrom30to64() { return from30to64; }
    void setFrom30to64(Integer from30to64) { this.from30to64 = from30to64; }
    Integer getOver64() { return over64; }
    void setOver64(Integer over64) { this.over64 = over64; }
    Integer getWithDisabilities() { return withDisabilities; }
    void setWithDisabilities(Integer withDisabilities) { this.withDisabilities = withDisabilities; }
    Integer getThirdCountryNationals() { return thirdCountryNationals; }
    void setThirdCountryNationals(Integer thirdCountryNationals) { this.thirdCountryNationals = thirdCountryNationals; }
    Integer getForeignersAndMinorities() { return foreignersAndMinorities; }
    void setForeignersAndMinorities(Integer foreignersAndMinorities) { this.foreignersAndMinorities = foreignersAndMinorities; }
    Integer getHomeless() { return homeless; }
    void setHomeless(Integer homeless) { this.homeless = homeless; }
    Integer getHouseholdsToPublicServices() { return householdsToPublicServices; }
    void setHouseholdsToPublicServices(Integer v) { this.householdsToPublicServices = v; }
    Integer getHouseholdsToPrivateServices() { return householdsToPrivateServices; }
    void setHouseholdsToPrivateServices(Integer v) { this.householdsToPrivateServices = v; }
    Instant getCreatedAt() { return createdAt; }
    void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    Instant getUpdatedAt() { return updatedAt; }
    void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    Instant getSubmittedAt() { return submittedAt; }
    void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }
    String getReceiptNumber() { return receiptNumber; }
    void setReceiptNumber(String receiptNumber) { this.receiptNumber = receiptNumber; }
    String getRejectionReason() { return rejectionReason; }
    void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    Instant getRejectedAt() { return rejectedAt; }
    void setRejectedAt(Instant rejectedAt) { this.rejectedAt = rejectedAt; }
    Instant getApprovedAt() { return approvedAt; }
    void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }
    Long getVersion() { return version; }
    void setVersion(Long version) { this.version = version; }
}
