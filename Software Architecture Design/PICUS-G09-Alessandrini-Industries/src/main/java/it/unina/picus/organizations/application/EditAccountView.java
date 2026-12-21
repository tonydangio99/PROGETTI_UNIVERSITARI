package it.unina.picus.organizations.application;

import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.OperatorCategory;

import java.time.LocalDate;
import java.util.UUID;

public record EditAccountView(
        UUID id,
        String displayName,
        Role role,
        String email,
        String municipalityCode,
        String address,
        String structureName,
        String taxCode,
        OperatorCategory operatorCategory,
        String firstName,
        String lastName,
        String gender,
        LocalDate birthDate,
        String birthPlace,
        String iban,
        String phone
) {
    public EditAccountView(
            UUID id,
            String displayName,
            Role role,
            String email,
            String municipalityCode,
            String address,
            String structureName,
            String taxCode,
            OperatorCategory operatorCategory,
            String firstName,
            String lastName,
            String gender,
            LocalDate birthDate,
            String birthPlace,
            String iban) {
        this(id, displayName, role, email, municipalityCode, address, structureName, taxCode,
                operatorCategory, firstName, lastName, gender, birthDate, birthPlace, iban, null);
    }
}
