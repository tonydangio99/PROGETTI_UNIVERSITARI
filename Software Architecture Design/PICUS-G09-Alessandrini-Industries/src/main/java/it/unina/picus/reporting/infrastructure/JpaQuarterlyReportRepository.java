package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.BeneficiaryCounts;
import it.unina.picus.reporting.domain.Effort;
import it.unina.picus.reporting.domain.Employment;
import it.unina.picus.reporting.domain.PersonalData;
import it.unina.picus.reporting.domain.QuarterlyReport;
import it.unina.picus.reporting.domain.QuarterlyReportRepository;
import it.unina.picus.reporting.domain.ReportStatus;
import it.unina.picus.reporting.domain.ReportingPeriod;
import it.unina.picus.reporting.domain.ServiceNetwork;
import it.unina.picus.reporting.domain.SubmittedReportHeader;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class JpaQuarterlyReportRepository implements QuarterlyReportRepository {

    private final SpringDataQuarterlyReportRepository springData;

    JpaQuarterlyReportRepository(SpringDataQuarterlyReportRepository springData) {
        this.springData = springData;
    }

    @Override
    public QuarterlyReport save(QuarterlyReport report) {
        return toDomain(springData.saveAndFlush(toEntity(report)));
    }

    @Override
    public Optional<QuarterlyReport> findById(UUID id) {
        return springData.findById(id).map(JpaQuarterlyReportRepository::toDomain);
    }

    @Override
    public Optional<QuarterlyReport> findByIdAndOperatorId(UUID id, UUID operatorId) {
        return springData.findByIdAndOperatorId(id, operatorId).map(JpaQuarterlyReportRepository::toDomain);
    }

    @Override
    public boolean existsById(UUID id) {
        return springData.existsById(id);
    }

    @Override
    public Optional<QuarterlyReport> findByOperatorIdAndPeriod(UUID operatorId, ReportingPeriod period) {
        return springData.findByOperatorIdAndPeriodYearAndPeriodQuarter(operatorId, period.year(), period.quarter())
                .map(JpaQuarterlyReportRepository::toDomain);
    }

    @Override
    public List<QuarterlyReport> findByOperatorId(UUID operatorId) {
        return springData.findByOperatorIdOrderByPeriodYearDescPeriodQuarterDesc(operatorId).stream()
                .map(JpaQuarterlyReportRepository::toDomain)
                .toList();
    }

    @Override
    public List<SubmittedReportHeader> findSubmittedHeaders(ReportingPeriod period, UUID operatorId) {
        Integer year = period == null ? null : period.year();
        Integer quarter = period == null ? null : period.quarter();
        return springData.findSubmittedHeaders(ReportStatus.BOZZA, year, quarter, operatorId).stream()
                .map(row -> new SubmittedReportHeader(
                        row.id(),
                        row.operatorId(),
                        new ReportingPeriod(row.periodYear(), row.periodQuarter()),
                        row.status(),
                        row.submittedAt(),
                        row.households(),
                        row.beneficiaries(),
                        row.rejectionReason()))
                .toList();
    }

    private static QuarterlyReportEntity toEntity(QuarterlyReport r) {
        QuarterlyReportEntity e = new QuarterlyReportEntity();
        e.setId(r.getId());
        e.setOperatorId(r.getOperatorId());
        e.setPeriodYear(r.getPeriod().year());
        e.setPeriodQuarter(r.getPeriod().quarter());
        e.setStatus(r.getStatus());
        PersonalData p = r.getPersonalData();
        e.setFirstName(p.firstName());
        e.setLastName(p.lastName());
        e.setBirthPlace(p.birthPlace());
        e.setBirthDate(p.birthDate() == null ? null : p.birthDate().toString());
        e.setFiscalCode(p.fiscalCode());
        Employment emp = r.getEmployment();
        e.setOperatorType(emp.operatorType());
        e.setContractType(emp.contractType());
        e.setLevel(emp.level());
        Effort eff = r.getEffort();
        e.setHourlyCost(eff.hourlyCost() == null ? null : eff.hourlyCost().toPlainString());
        e.setHours(eff.hours());
        BeneficiaryCounts b = r.getBeneficiaries();
        e.setHouseholds(b.households());
        e.setBeneficiaries(b.beneficiaries());
        e.setWomen(b.women());
        e.setMen(b.men());
        e.setUnder18(b.under18());
        e.setFrom18to29(b.from18to29());
        e.setFrom30to64(b.from30to64());
        e.setOver64(b.over64());
        e.setWithDisabilities(b.withDisabilities());
        e.setThirdCountryNationals(b.thirdCountryNationals());
        e.setForeignersAndMinorities(b.foreignersAndMinorities());
        e.setHomeless(b.homeless());
        ServiceNetwork s = r.getServiceNetwork();
        e.setHouseholdsToPublicServices(s.householdsToPublicServices());
        e.setHouseholdsToPrivateServices(s.householdsToPrivateServices());
        e.setCreatedAt(r.getCreatedAt());
        e.setUpdatedAt(r.getUpdatedAt());
        e.setSubmittedAt(r.getSubmittedAt());
        e.setReceiptNumber(r.getReceiptNumber());
        e.setRejectionReason(r.getRejectionReason());
        e.setRejectedAt(r.getRejectedAt());
        e.setApprovedAt(r.getApprovedAt());
        e.setVersion(r.getVersion());
        return e;
    }

    private static QuarterlyReport toDomain(QuarterlyReportEntity e) {
        return new QuarterlyReport(
                e.getId(), e.getOperatorId(),
                new ReportingPeriod(e.getPeriodYear(), e.getPeriodQuarter()),
                e.getStatus(),
                new PersonalData(e.getFirstName(), e.getLastName(), e.getBirthPlace(),
                        e.getBirthDate() == null ? null : LocalDate.parse(e.getBirthDate()),
                        e.getFiscalCode()),
                new Employment(e.getOperatorType(), e.getContractType(), e.getLevel()),
                new Effort(e.getHourlyCost() == null ? null : new BigDecimal(e.getHourlyCost()), e.getHours()),
                new BeneficiaryCounts(e.getHouseholds(), e.getBeneficiaries(), e.getWomen(), e.getMen(),
                        e.getUnder18(), e.getFrom18to29(), e.getFrom30to64(), e.getOver64(),
                        e.getWithDisabilities(), e.getThirdCountryNationals(),
                        e.getForeignersAndMinorities(), e.getHomeless()),
                new ServiceNetwork(e.getHouseholdsToPublicServices(), e.getHouseholdsToPrivateServices()),
                e.getCreatedAt(), e.getUpdatedAt(), e.getSubmittedAt(), e.getReceiptNumber(),
                e.getRejectionReason(), e.getRejectedAt(), e.getApprovedAt(), e.getVersion());
    }
}