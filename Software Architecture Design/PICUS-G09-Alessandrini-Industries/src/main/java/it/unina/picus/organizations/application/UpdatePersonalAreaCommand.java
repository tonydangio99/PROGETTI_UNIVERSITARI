package it.unina.picus.organizations.application;

/**
 * Comando di aggiornamento dei dati personali dalla pagina Area Personale (ADR-022).
 */
public record UpdatePersonalAreaCommand(
        String email,
        String firstName,
        String lastName,
        String gender,
        String iban,
        String structureName,
        String taxCode,
        String municipalityCode,
        String address,
        String phone
) {
    public UpdatePersonalAreaCommand(
            String email,
            String firstName,
            String lastName,
            String gender,
            String iban,
            String structureName,
            String taxCode,
            String municipalityCode,
            String address) {
        this(email, firstName, lastName, gender, iban, structureName, taxCode, municipalityCode, address, null);
    }
}
