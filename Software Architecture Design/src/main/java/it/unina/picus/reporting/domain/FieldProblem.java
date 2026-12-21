package it.unina.picus.reporting.domain;

/**
 * A wrong or missing value of the report (ADR-025, ADR-026).
 *
 * @param section number of the section the field belongs to (1–5)
 * @param field   name of the field, the same used by the web form
 * @param message message for the Operatore, in plain Italian
 */
public record FieldProblem(int section, String field, String message) {
}
