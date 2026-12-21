package it.unina.picus.reporting.domain;

/**
 * Section 4, "Destinatari aggregati" (ADR-025): only non-negative counts, never data about a single person.
 * Every field may be null while the report is a draft.
 */
public record BeneficiaryCounts(
        Integer households,
        Integer beneficiaries,
        Integer women,
        Integer men,
        Integer under18,
        Integer from18to29,
        Integer from30to64,
        Integer over64,
        Integer withDisabilities,
        Integer thirdCountryNationals,
        Integer foreignersAndMinorities,
        Integer homeless) {

    public static final BeneficiaryCounts EMPTY =
            new BeneficiaryCounts(null, null, null, null, null, null, null, null, null, null, null, null);

    /** Women + men, computed automatically on the form; null until both are filled in. */
    public Integer genderTotal() {
        return sum(women, men);
    }

    /** Sum of the four age bands; null until all of them are filled in. */
    public Integer ageTotal() {
        return sum(under18, from18to29, from30to64, over64);
    }

    private static Integer sum(Integer... values) {
        int total = 0;
        for (Integer v : values) {
            if (v == null) {
                return null;
            }
            total += v;
        }
        return total;
    }
}
