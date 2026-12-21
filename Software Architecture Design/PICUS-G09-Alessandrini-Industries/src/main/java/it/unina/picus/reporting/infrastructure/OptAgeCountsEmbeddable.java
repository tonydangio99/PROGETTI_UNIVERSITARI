package it.unina.picus.reporting.infrastructure;

import it.unina.picus.reporting.domain.OptAgeCounts;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Optional age subdivision columns of {@code opt_quarterly_report_measures} (ADR-034). */
@Embeddable
class OptAgeCountsEmbeddable {

    @Column(name = "age_under18")
    private Integer under18;

    @Column(name = "age_from18to29")
    private Integer from18to29;

    @Column(name = "age_from30to64")
    private Integer from30to64;

    @Column(name = "age_over64")
    private Integer over64;

    protected OptAgeCountsEmbeddable() {
    }

    OptAgeCountsEmbeddable(OptAgeCounts ages) {
        if (ages != null) {
            this.under18 = ages.under18();
            this.from18to29 = ages.from18to29();
            this.from30to64 = ages.from30to64();
            this.over64 = ages.over64();
        }
    }

    OptAgeCounts toDomain() {
        return new OptAgeCounts(under18, from18to29, from30to64, over64);
    }
}
