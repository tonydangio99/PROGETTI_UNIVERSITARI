package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.OptMeasureCount;
import it.unina.picus.reporting.domain.OptQuarterlyReport;
import it.unina.picus.reporting.domain.OptQuarterlyReportRepository;
import it.unina.picus.reporting.domain.OptReportStatus;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Repository
class JpaOptQuarterlyReportRepository implements OptQuarterlyReportRepository {

    private final SpringDataOptQuarterlyReportRepository springData;

    JpaOptQuarterlyReportRepository(SpringDataOptQuarterlyReportRepository springData) {
        this.springData = springData;
    }

    @Override
    public OptQuarterlyReport save(OptQuarterlyReport report) {
        return toDomain(springData.saveAndFlush(toEntity(report)));
    }

    @Override
    public Optional<OptQuarterlyReport> findById(UUID id) {
        return springData.findById(id).map(JpaOptQuarterlyReportRepository::toDomain);
    }

    @Override
    public Optional<OptQuarterlyReport> findByIdAndOptId(UUID id, UUID optId) {
        return springData.findByIdAndOptId(id, optId).map(JpaOptQuarterlyReportRepository::toDomain);
    }

    @Override
    public boolean existsById(UUID id) {
        return springData.existsById(id);
    }

    @Override
    public Optional<OptQuarterlyReport> findByOptIdAndPeriod(UUID optId, ReportingPeriod period) {
        return springData.findByOptIdAndPeriodYearAndPeriodQuarter(optId, period.year(), period.quarter())
                .map(JpaOptQuarterlyReportRepository::toDomain);
    }

    @Override
    public List<OptQuarterlyReport> findByOptId(UUID optId) {
        return springData.findByOptIdOrderByPeriodYearDescPeriodQuarterDesc(optId).stream()
                .map(JpaOptQuarterlyReportRepository::toDomain)
                .toList();
    }

    @Override
    public List<OptQuarterlyReport> findByPeriod(ReportingPeriod period) {
        return springData.findByPeriodYearAndPeriodQuarter(period.year(), period.quarter()).stream()
                .map(JpaOptQuarterlyReportRepository::toDomain)
                .toList();
    }

    @Override
    public List<OptQuarterlyReport> findAllSubmitted() {
        return springData.findByStatusOrderBySubmittedAtDesc(OptReportStatus.INVIATA).stream()
                .map(JpaOptQuarterlyReportRepository::toDomain)
                .toList();
    }

    private static OptQuarterlyReportEntity toEntity(OptQuarterlyReport r) {
        OptQuarterlyReportEntity e = new OptQuarterlyReportEntity();
        e.setId(r.getId());
        e.setOptId(r.getOptId());
        e.setPeriodYear(r.getPeriod().year());
        e.setPeriodQuarter(r.getPeriod().quarter());
        e.setStatus(r.getStatus());
        e.setMeasures(r.getLines().stream()
                .map(line -> new OptMeasureCountEmbeddable(
                        line.measureId(), line.measureName(), line.beneficiaries(), line.ages()))
                .collect(Collectors.toCollection(java.util.ArrayList::new)));
        e.setCreatedAt(r.getCreatedAt());
        e.setUpdatedAt(r.getUpdatedAt());
        e.setSubmittedAt(r.getSubmittedAt());
        e.setReceiptNumber(r.getReceiptNumber());
        e.setVersion(r.getVersion());
        return e;
    }

    private static OptQuarterlyReport toDomain(OptQuarterlyReportEntity e) {
        List<OptMeasureCount> lines = e.getMeasures().stream()
                .map(m -> new OptMeasureCount(m.getMeasureId(), m.getMeasureName(), m.getBeneficiaries(), m.getAges()))
                .toList();
        return new OptQuarterlyReport(e.getId(), e.getOptId(),
                new ReportingPeriod(e.getPeriodYear(), e.getPeriodQuarter()), e.getStatus(), lines,
                e.getCreatedAt(), e.getUpdatedAt(), e.getSubmittedAt(), e.getReceiptNumber(), e.getVersion());
    }
}
