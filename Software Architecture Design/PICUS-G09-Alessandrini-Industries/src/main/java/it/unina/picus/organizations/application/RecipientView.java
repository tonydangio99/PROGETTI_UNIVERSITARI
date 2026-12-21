package it.unina.picus.organizations.application;

import it.unina.picus.organizations.api.RecipientType;

import java.util.List;
import java.util.UUID;

/**
 * One row of the Banco's list of OPT and Operatori (US#13, AC4, US#18), used only by organizations.web.
 * Other modules read recipients through RecipientDto (ADR-007), which stays minimal.
 */
public record RecipientView(
        UUID id,
        String name,
        RecipientType type,
        String city,
        String contactEmail,
        String phone,
        List<String> offeredMeasureNames,
        List<String> availabilitySummaries,
        boolean availableForNewRequests,
        String availabilityStatusLabel,
        Double distanceKm
) {
    public RecipientView(UUID id, String name, RecipientType type, String city,
                         String contactEmail, String phone, List<String> offeredMeasureNames) {
        this(id, name, type, city, contactEmail, phone, offeredMeasureNames, List.of(), true, "Disponibile", null);
    }

    public RecipientView(UUID id, String name, RecipientType type, String city,
                         String contactEmail, String phone, List<String> offeredMeasureNames,
                         List<String> availabilitySummaries) {
        this(id, name, type, city, contactEmail, phone, offeredMeasureNames, availabilitySummaries, true, "Disponibile", null);
    }

    public RecipientView(UUID id, String name, RecipientType type, String city,
                         String contactEmail, String phone, List<String> offeredMeasureNames,
                         List<String> availabilitySummaries,
                         boolean availableForNewRequests,
                         String availabilityStatusLabel) {
        this(id, name, type, city, contactEmail, phone, offeredMeasureNames, availabilitySummaries,
                availableForNewRequests, availabilityStatusLabel, null);
    }
}
