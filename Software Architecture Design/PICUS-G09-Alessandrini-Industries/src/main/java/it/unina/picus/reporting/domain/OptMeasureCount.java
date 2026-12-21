package it.unina.picus.reporting.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Total number of people assisted by one OPT for one measure in a quarter (ADR-034).
 * The measure name is a snapshot taken when the row is added to the report, so an already
 * reported measure does not change if the catalog entry is later renamed or deactivated.
 * {@code beneficiaries} is null while the count has not been typed yet (draft only) and
 * may be 0 when nobody received the measure. {@code ages} is the optional subdivision by
 * age band (see {@link OptAgeCounts}); it never replaces the total.
 */
public record OptMeasureCount(UUID measureId, String measureName, Integer beneficiaries, OptAgeCounts ages) {

    public OptMeasureCount {
        Objects.requireNonNull(measureId);
        Objects.requireNonNull(measureName);
        ages = ages == null ? OptAgeCounts.EMPTY : ages;
    }

    /** A row without an age subdivision (the common case). */
    public OptMeasureCount(UUID measureId, String measureName, Integer beneficiaries) {
        this(measureId, measureName, beneficiaries, OptAgeCounts.EMPTY);
    }

    public OptMeasureCount withBeneficiaries(Integer beneficiaries) {
        return new OptMeasureCount(measureId, measureName, beneficiaries, ages);
    }

    public OptMeasureCount withAges(OptAgeCounts ages) {
        return new OptMeasureCount(measureId, measureName, beneficiaries, ages);
    }
}
