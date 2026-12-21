package it.unina.picus.organizations.application;

import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.OperatorCategory;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Vista dei dati dell'utente autenticato per la pagina Area Personale (ADR-022).
 */
public record PersonalAreaView(
        UUID id,
        Role role,
        String roleLabel,
        String email,
        OperatorCategory operatorCategory,
        boolean ibanEditable,
        String structureName,
        String firstName,
        String lastName,
        String gender,
        String birthPlace,
        LocalDate birthDate,
        String taxCode,
        String iban,
        String city,
        String municipalityCode,
        String address,
        boolean hasAvatar,
        String phone
) {
    public PersonalAreaView(
            UUID id,
            Role role,
            String roleLabel,
            String email,
            OperatorCategory operatorCategory,
            boolean ibanEditable,
            String structureName,
            String firstName,
            String lastName,
            String gender,
            String birthPlace,
            LocalDate birthDate,
            String taxCode,
            String iban,
            String city,
            String municipalityCode,
            String address,
            boolean hasAvatar) {
        this(id, role, roleLabel, email, operatorCategory, ibanEditable, structureName, firstName,
                lastName, gender, birthPlace, birthDate, taxCode, iban, city, municipalityCode,
                address, hasAvatar, null);
    }
}
