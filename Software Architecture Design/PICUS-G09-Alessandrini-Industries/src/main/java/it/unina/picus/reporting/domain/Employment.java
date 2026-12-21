package it.unina.picus.reporting.domain;

/** Section 2, "Tipologia e contratto" (ADR-025). Every field may be null while the report is a draft. */
public record Employment(OperatorType operatorType, ContractType contractType, OperatorLevel level) {

    public static final Employment EMPTY = new Employment(null, null, null);
}
