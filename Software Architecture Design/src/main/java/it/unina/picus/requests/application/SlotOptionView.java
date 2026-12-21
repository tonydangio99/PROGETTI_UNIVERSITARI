package it.unina.picus.requests.application;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Opzione di slot selezionabile nel form di accettazione di un incarico (US#21, ADR-015, ADR-020).
 */
public record SlotOptionView(
        UUID id,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime
) {}
