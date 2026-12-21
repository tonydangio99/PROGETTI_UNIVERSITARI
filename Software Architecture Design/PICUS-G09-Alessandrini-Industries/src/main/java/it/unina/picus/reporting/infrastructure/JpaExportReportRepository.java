package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.ExportReportRepository;
import it.unina.picus.reporting.domain.ExportReportRow;
import it.unina.picus.reporting.domain.ReportStatus;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
class JpaExportReportRepository implements ExportReportRepository {

    private final SpringDataExportReportRepository springData;

    JpaExportReportRepository(SpringDataExportReportRepository springData) {
        this.springData = springData;
    }

    @Override
    public long countApprovedForPeriodAndOperator(ReportingPeriod period, UUID operatorId) {
        return springData.countApproved(
                ReportStatus.APPROVATA, period.year(), period.quarter(), operatorId);
    }

    @Override
    public ExportReportPage findApprovedPage(ReportingPeriod period, UUID operatorId, int pageNumber, int pageSize) {
        Page<QuarterlyReportEntity> page =
                springData.findApprovedPage(
                        ReportStatus.APPROVATA,
                        period.year(),
                        period.quarter(),
                        operatorId,
                        PageRequest.of(pageNumber, pageSize)
                );
        List<ExportReportRow> rows = page.getContent().stream()
                .map(e -> new ExportReportRow(
                        e.getId(),
                        e.getOperatorId(),
                        new ReportingPeriod(e.getPeriodYear(), e.getPeriodQuarter()),
                        e.getFirstName(),
                        e.getLastName(),
                        e.getBirthPlace(),
                        e.getBirthDate() == null ? null : LocalDate.parse(e.getBirthDate()),
                        e.getFiscalCode(),
                        e.getOperatorType(),
                        e.getContractType(),
                        e.getLevel(),
                        e.getHours(),
                        e.getHouseholds(),
                        e.getBeneficiaries(),
                        e.getWomen(),
                        e.getMen(),
                        e.getUnder18(),
                        e.getFrom18to29(),
                        e.getFrom30to64(),
                        e.getOver64(),
                        e.getWithDisabilities(),
                        e.getThirdCountryNationals(),
                        e.getForeignersAndMinorities(),
                        e.getHomeless(),
                        e.getHouseholdsToPublicServices(),
                        e.getHouseholdsToPrivateServices(),
                        e.getSubmittedAt()
                ))
                .toList();
        return new ExportReportPage(rows, page.hasNext());
    }

    @Override
    public List<ReportingPeriod> findDistinctApprovedPeriods() {
        return springData.findDistinctPeriodsByStatus(ReportStatus.APPROVATA).stream()
                .map(k -> new ReportingPeriod(k.year(), k.quarter()))
                .toList();
    }

    @Override
    public List<UUID> findDistinctApprovedOperatorIds() {
        return springData.findDistinctOperatorIdsByStatus(ReportStatus.APPROVATA);
    }
}
