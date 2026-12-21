package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.OptAgeCounts;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;

import java.util.UUID;

/** One row of {@code opt_quarterly_report_measures}: measure snapshot and its total count (ADR-034). */
@Embeddable
class OptMeasureCountEmbeddable {

    @Column(name = "measure_id", nullable = false)
    private UUID measureId;

    @Column(name = "measure_name", nullable = false, length = 255)
    private String measureName;

    private Integer beneficiaries;

    @Embedded
    private OptAgeCountsEmbeddable ages;

    protected OptMeasureCountEmbeddable() {
    }

    OptMeasureCountEmbeddable(UUID measureId, String measureName, Integer beneficiaries) {
        this(measureId, measureName, beneficiaries, OptAgeCounts.EMPTY);
    }

    OptMeasureCountEmbeddable(UUID measureId, String measureName, Integer beneficiaries, OptAgeCounts ages) {
        this.measureId = measureId;
        this.measureName = measureName;
        this.beneficiaries = beneficiaries;
        this.ages = new OptAgeCountsEmbeddable(ages);
    }

    UUID getMeasureId() { return measureId; }
    String getMeasureName() { return measureName; }
    Integer getBeneficiaries() { return beneficiaries; }
    OptAgeCounts getAges() { return ages == null ? OptAgeCounts.EMPTY : ages.toDomain(); }
}
