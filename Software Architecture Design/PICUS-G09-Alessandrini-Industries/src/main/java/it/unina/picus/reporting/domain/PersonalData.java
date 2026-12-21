package it.unina.picus.reporting.domain;

import java.time.LocalDate;

/**
 * Section 1, "Dati anagrafici" (ADR-025). Stored encrypted (ADR-027).
 * Every field may be null while the report is a draft.
 */
public record PersonalData(String firstName, String lastName, String birthPlace,
                           LocalDate birthDate, String fiscalCode) {

    public static final PersonalData EMPTY = new PersonalData(null, null, null, null, null);

    public PersonalData {
        firstName = blankToNull(firstName);
        lastName = blankToNull(lastName);
        birthPlace = blankToNull(birthPlace);
        fiscalCode = fiscalCode == null || fiscalCode.isBlank() ? null : fiscalCode.trim().toUpperCase();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Never prints the personal data in logs (ADR-027). */
    @Override
    public String toString() {
        return "PersonalData[***]";
    }
}
