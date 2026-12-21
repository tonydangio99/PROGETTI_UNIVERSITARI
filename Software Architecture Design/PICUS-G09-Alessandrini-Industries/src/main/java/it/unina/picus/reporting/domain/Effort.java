package it.unina.picus.reporting.domain;

import java.math.BigDecimal;

/**
 * Section 3, "Impegno e costo" (ADR-025). The gross hourly cost is stored encrypted (ADR-027).
 * Every field may be null while the report is a draft.
 */
public record Effort(BigDecimal hourlyCost, Integer hours) {

    public static final Effort EMPTY = new Effort(null, null);

    /** Never prints the hourly cost in logs (ADR-027). */
    @Override
    public String toString() {
        return "Effort[hourlyCost=***, hours=" + hours + "]";
    }
}
