package it.unina.picus.reporting.domain;

/**
 * Optional age subdivision of the assisted people of one measure (ADR-034), using the same
 * four age bands as the Operatore's quarterly report (ADR-025, section 4): under 18, 18-29,
 * 30-64, 65 and over. Every field may be null: when the OPT does not want to differentiate,
 * all four stay empty and only the measure total counts; when any band is filled in, a
 * submission requires all four bands and their sum to match the measure total.
 */
public record OptAgeCounts(Integer under18, Integer from18to29, Integer from30to64, Integer over64) {

    public static final OptAgeCounts EMPTY = new OptAgeCounts(null, null, null, null);

    /** Whether the OPT started differentiating this measure by age at all. */
    public boolean anyPresent() {
        return under18 != null || from18to29 != null || from30to64 != null || over64 != null;
    }

    /** Whether all four bands have a count (0 allowed). */
    public boolean isComplete() {
        return under18 != null && from18to29 != null && from30to64 != null && over64 != null;
    }

    /** Sum of the four age bands; null until all of them are filled in. */
    public Integer ageTotal() {
        if (!isComplete()) {
            return null;
        }
        return under18 + from18to29 + from30to64 + over64;
    }
}
