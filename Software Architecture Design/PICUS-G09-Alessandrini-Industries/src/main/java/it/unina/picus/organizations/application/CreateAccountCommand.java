package it.unina.picus.organizations.application;

import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.OperatorCategory;

import java.time.LocalDate;

public record CreateAccountCommand(
        Role role,
        String email,
        String municipalityCode,
        String address,
        // Campi OPT
        String structureName,
        String taxCode,
        // Campi Operatore
        OperatorCategory operatorCategory,
        String firstName,
        String lastName,
        String gender,
        LocalDate birthDate,
        String birthPlace,
        String iban,
        String taxCodeOverride,
        String phone
) {
    public CreateAccountCommand(
            Role role,
            String email,
            String municipalityCode,
            String structureName,
            String taxCode,
            OperatorCategory operatorCategory,
            String firstName,
            String lastName,
            String gender,
            LocalDate birthDate,
            String birthPlace,
            String iban,
            String taxCodeOverride) {
        this(role, email, municipalityCode, null, structureName, taxCode, operatorCategory,
                firstName, lastName, gender, birthDate, birthPlace, iban, taxCodeOverride, null);
    }

    public CreateAccountCommand(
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
            String taxCodeOverride) {
        this(role, email, municipalityCode, address, structureName, taxCode, operatorCategory,
                firstName, lastName, gender, birthDate, birthPlace, iban, taxCodeOverride, null);
    }
}
