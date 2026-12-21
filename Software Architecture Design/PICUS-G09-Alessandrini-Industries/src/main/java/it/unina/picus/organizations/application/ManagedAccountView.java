package it.unina.picus.organizations.application;

import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;

import java.util.UUID;

public record ManagedAccountView(
        UUID id,
        String displayName,
        RecipientType type,
        OperatorCategory operatorCategory,
        String categoryLabel,
        String email,
        String taxCode,
        String iban,
        String city,
        String address,
        boolean active,
        String phone
) {
    public ManagedAccountView(
            UUID id,
            String displayName,
            RecipientType type,
            OperatorCategory operatorCategory,
            String categoryLabel,
            String email,
            String taxCode,
            String iban,
            String city,
            String address,
            boolean active) {
        this(id, displayName, type, operatorCategory, categoryLabel, email, taxCode, iban, city, address, active, null);
    }
}
