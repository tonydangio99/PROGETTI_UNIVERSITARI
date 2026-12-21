package it.unina.picus.organizations.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Public read-only query contract of the organizations module (ADR-005, ADR-007).
 * Only active OPT and Operatori are returned.
 * Slot booking goes through {@link AvailabilityReservationService} (ADR-020).
 */
public interface RecipientQueryService {
    List<RecipientDto> findAllActive();
    List<RecipientDto> findActiveByMeasure(UUID measureId);
    /** The recipient whose id is this user id (same id, ADR-005), only if active. */
    Optional<RecipientDto> findByUserId(UUID userId);

    /**
     * Personal data of the recipient with this user id (same id, ADR-005), only if
     * active: used by reporting to prefill section 1 of a new draft (ADR-026).
     * Default empty for implementations that do not expose it.
     */
    default Optional<RecipientPersonalData> findPersonalDataByUserId(UUID userId) {
        return Optional.empty();
    }

    /**
     * Measures declared as offered by the recipient with this user id (same id, ADR-005), only
     * if active: used by reporting to build the lines of a new OPT quarterly report (ADR-034).
     * Default empty for implementations that do not expose it.
     */
    default Set<UUID> findOfferedMeasureIdsByUserId(UUID userId) {
        return Set.of();
    }

    /**
     * Measures offered by the user at any moment of {@code [fromInclusive, toExclusive)}: the
     * currently offered set plus the recorded declaration history (ADR-034), so a measure
     * removed mid-quarter still belongs to that quarter's OPT report. Implementations that
     * only know the current set fall back to {@link #findOfferedMeasureIdsByUserId(UUID)}.
     */
    default Set<UUID> findOfferedMeasureIdsDuring(UUID userId, LocalDate fromInclusive, LocalDate toExclusive) {
        return findOfferedMeasureIdsByUserId(userId);
    }

    /** Batch lookup of active recipients by id (ADR-016). */
    default List<RecipientDto> findByIds(Set<UUID> ids) {
        return List.of();
    }

    /**
     * Display names by id for historical data such as read receipts (ADR-009). Unlike the other
     * methods it also includes deactivated recipients; removed ones are missing from the map (ADR-024).
     */
    default Map<UUID, String> findDisplayNamesByIds(Set<UUID> ids) {
        return Map.of();
    }

    /** Batch lookup of recipient cities by id (ADR-016, ADR-017). */
    default Map<UUID, String> findCitiesByIds(Set<UUID> ids) {
        return Map.of();
    }

    /**
     * Batch lookup of recipient phone numbers by id. Like display names, it also
     * includes deactivated recipients (historical views); recipients without a
     * phone number are missing from the map. Default empty for implementations
     * that do not expose it.
     */
    default Map<UUID, String> findPhonesByIds(Set<UUID> ids) {
        return Map.of();
    }

    /**
     * Calcola la distanza in km (Haversine) tra l'OPT richiedente e ciascun erogatore candidato (ADR-016, ADR-019).
     * Gli erogatori per cui non è possibile determinare la distanza restano assenti dalla mappa.
     */
    default Map<UUID, Double> findDistancesFromRequester(UUID requesterId, Set<UUID> candidateIds) {
        return Map.of();
    }

    /**
     * Coordinate del comune di ciascun soggetto (ADR-019), risolto come per le distanze:
     * codice ISTAT, poi nome della città. I soggetti senza comune riconoscibile restano assenti dalla mappa.
     */
    default Map<UUID, GeoPointDto> findCoordinatesByIds(Set<UUID> ids) {
        return Map.of();
    }

    /** Returns the chronological availability slots of an active OPT or Operatore (ADR-015). */
    default List<AvailabilitySlotDto> findAvailabilitiesByOperatorId(UUID recipientId) {
        return List.of();
    }

    /** Returns active Operatori available for the given date and optional time window (ADR-015). */
    default List<RecipientDto> findAvailableOperators(LocalDate date, LocalTime startTime, LocalTime endTime) {
        return List.of();
    }

    /** Returns active OPT and Operatori available for the given measure, date and optional time window. */
    default List<RecipientDto> findAvailableRecipients(UUID measureId, LocalDate date, LocalTime startTime, LocalTime endTime) {
        return List.of();
    }
}
