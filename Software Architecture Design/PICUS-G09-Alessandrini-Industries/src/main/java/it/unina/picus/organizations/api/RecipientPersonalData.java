package it.unina.picus.organizations.api;

import java.time.LocalDate;

/**
 * Personal data of a recipient, exposed read-only to other modules that need it
 * for their own flows (ADR-005): the reporting module copies it into section 1
 * of a new quarterly report draft ("Dati anagrafici", ADR-026), so the Operatore
 * does not have to type it again every quarter. Fields may be null when the
 * profile does not have them yet.
 */
public record RecipientPersonalData(
        String firstName,
        String lastName,
        String birthPlace,
        LocalDate birthDate,
        String taxCode
) {
}
