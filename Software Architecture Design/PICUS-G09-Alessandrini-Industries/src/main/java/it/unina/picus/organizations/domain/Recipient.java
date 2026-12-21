package it.unina.picus.organizations.domain;

import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class Recipient {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final UUID id;
    private final String name;
    private final RecipientType type;
    private final OperatorCategory operatorCategory;
    private final String firstName;
    private final String lastName;
    private final String gender;
    private final String birthPlace;
    private final LocalDate birthDate;
    private final String taxCode;
    private final String iban;
    private final String city;
    private final String municipalityCode;
    private final String address;
    private final String contactEmail;
    private final String phone;
    private final Set<UUID> offeredMeasureIds;
    private final Set<AvailabilitySlot> availabilities;
    private boolean temporarilyUnavailable;
    private boolean assignmentLimitReached;
    private final boolean active;
    /** Optimistic locking version, null for a recipient not saved yet (ADR-020). */
    private final Long version;

    public Recipient(UUID id, String name, RecipientType type, String city,
                     String contactEmail, String phone, Set<UUID> offeredMeasureIds, boolean active) {
        this(id, name, type, city, null, contactEmail, phone, offeredMeasureIds, Set.of(), false, false, active, null);
    }

    public Recipient(UUID id, String name, RecipientType type, String city, String municipalityCode,
                     String contactEmail, String phone, Set<UUID> offeredMeasureIds, boolean active) {
        this(id, name, type, city, municipalityCode, contactEmail, phone, offeredMeasureIds, Set.of(), false, false, active, null);
    }

    public Recipient(UUID id, String name, RecipientType type, String city,
                     String contactEmail, String phone, Set<UUID> offeredMeasureIds,
                     Set<AvailabilitySlot> availabilities, boolean active) {
        this(id, name, type, city, null, contactEmail, phone, offeredMeasureIds, availabilities, false, false, active, null);
    }

    public Recipient(UUID id, String name, RecipientType type, String city, String municipalityCode,
                     String contactEmail, String phone, Set<UUID> offeredMeasureIds,
                     Set<AvailabilitySlot> availabilities, boolean active) {
        this(id, name, type, city, municipalityCode, contactEmail, phone, offeredMeasureIds, availabilities, false, false, active, null);
    }

    public Recipient(UUID id, String name, RecipientType type, String city,
                     String contactEmail, String phone, Set<UUID> offeredMeasureIds,
                     Set<AvailabilitySlot> availabilities,
                     boolean temporarilyUnavailable, boolean assignmentLimitReached, boolean active) {
        this(id, name, type, city, null, contactEmail, phone, offeredMeasureIds, availabilities,
                temporarilyUnavailable, assignmentLimitReached, active, null);
    }

    public Recipient(UUID id, String name, RecipientType type, String city,
                     String contactEmail, String phone, Set<UUID> offeredMeasureIds,
                     Set<AvailabilitySlot> availabilities,
                     boolean temporarilyUnavailable, boolean assignmentLimitReached, boolean active,
                     Long version) {
        this(id, name, type, city, null, contactEmail, phone, offeredMeasureIds, availabilities,
                temporarilyUnavailable, assignmentLimitReached, active, version);
    }

    public Recipient(UUID id, String name, RecipientType type, String city, String municipalityCode,
                     String contactEmail, String phone, Set<UUID> offeredMeasureIds,
                     Set<AvailabilitySlot> availabilities,
                     boolean temporarilyUnavailable, boolean assignmentLimitReached, boolean active,
                     Long version) {
        this(id, name, type, null, null, null, null, null, null, null, null,
                city, municipalityCode, contactEmail, phone, offeredMeasureIds, availabilities,
                temporarilyUnavailable, assignmentLimitReached, active, version);
    }

    public Recipient(UUID id,
                     String name,
                     RecipientType type,
                     OperatorCategory operatorCategory,
                     String firstName,
                     String lastName,
                     String gender,
                     String birthPlace,
                     LocalDate birthDate,
                     String taxCode,
                     String iban,
                     String city,
                     String municipalityCode,
                     String contactEmail,
                     String phone,
                     Set<UUID> offeredMeasureIds,
                     Set<AvailabilitySlot> availabilities,
                     boolean temporarilyUnavailable,
                     boolean assignmentLimitReached,
                     boolean active,
                     Long version) {
        this(id, name, type, operatorCategory, firstName, lastName, gender, birthPlace, birthDate,
                taxCode, iban, city, municipalityCode, null, contactEmail, phone,
                offeredMeasureIds, availabilities, temporarilyUnavailable, assignmentLimitReached, active, version);
    }

    public Recipient(UUID id,
                     String name,
                     RecipientType type,
                     OperatorCategory operatorCategory,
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
                     String contactEmail,
                     String phone,
                     Set<UUID> offeredMeasureIds,
                     Set<AvailabilitySlot> availabilities,
                     boolean temporarilyUnavailable,
                     boolean assignmentLimitReached,
                     boolean active,
                     Long version) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.operatorCategory = operatorCategory;
        this.firstName = firstName;
        this.lastName = lastName;
        this.gender = gender;
        this.birthPlace = birthPlace;
        this.birthDate = birthDate;
        this.taxCode = taxCode;
        this.iban = iban;
        this.city = city;
        this.municipalityCode = (municipalityCode != null && !municipalityCode.isBlank())
                ? municipalityCode.trim()
                : null;
        this.address = (address != null && !address.isBlank()) ? address.trim() : null;
        this.contactEmail = contactEmail;
        this.phone = phone;
        this.offeredMeasureIds = new HashSet<>(offeredMeasureIds != null ? offeredMeasureIds : Set.of());
        this.availabilities = new HashSet<>(availabilities != null ? availabilities : Set.of());
        this.temporarilyUnavailable = temporarilyUnavailable;
        this.assignmentLimitReached = assignmentLimitReached;
        this.active = active;
        this.version = version;
    }

    public static Recipient createOpt(UUID id,
                                      String structureName,
                                      String city,
                                      String municipalityCode,
                                      String address,
                                      String referentEmail,
                                      String referentTaxCode) {
        return createOpt(id, structureName, city, municipalityCode, address, referentEmail, referentTaxCode, null);
    }

    public static Recipient createOpt(UUID id,
                                      String structureName,
                                      String city,
                                      String municipalityCode,
                                      String address,
                                      String referentEmail,
                                      String referentTaxCode,
                                      String phone) {
        return new Recipient(
                id,
                structureName,
                RecipientType.OPT,
                null,
                null,
                null,
                null,
                null,
                null,
                referentTaxCode,
                null,
                city,
                municipalityCode,
                address,
                referentEmail,
                phone,
                Set.of(),
                Set.of(),
                false,
                false,
                true,
                null
        );
    }

    public static Recipient createOperatore(UUID id,
                                            String displayName,
                                            OperatorCategory category,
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
                                            String email) {
        return createOperatore(id, displayName, category, firstName, lastName, gender, birthPlace,
                birthDate, taxCode, iban, city, municipalityCode, address, email, null);
    }

    public static Recipient createOperatore(UUID id,
                                            String displayName,
                                            OperatorCategory category,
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
                                            String email,
                                            String phone) {
        return new Recipient(
                id,
                displayName,
                RecipientType.OPERATORE,
                category,
                firstName,
                lastName,
                gender,
                birthPlace,
                birthDate,
                taxCode,
                iban,
                city,
                municipalityCode,
                address,
                email,
                phone,
                Set.of(),
                Set.of(),
                false,
                false,
                true,
                null
        );
    }

    /**
     * Atomically validates and adds one or more availability slots for an active OPT or OPERATORE.
     */
    public void addAvailabilities(List<AvailabilitySlot> candidateSlots) {
        if (!this.active) {
            throw new IllegalStateException("Un erogatore non attivo non può registrare disponibilità orarie");
        }
        if (candidateSlots == null || candidateSlots.isEmpty()) {
            throw new IllegalArgumentException("Selezionare almeno una data o un giorno della settimana");
        }

        for (int i = 0; i < candidateSlots.size(); i++) {
            AvailabilitySlot candidate = candidateSlots.get(i);

            if (!this.offeredMeasureIds.contains(candidate.measureId())) {
                throw new IllegalArgumentException(
                        "La misura selezionata non rientra tra quelle offerte dal tuo profilo"
                );
            }

            for (AvailabilitySlot existing : this.availabilities) {
                if (candidate.overlapsWith(existing)) {
                    throw new IllegalArgumentException(String.format(
                            "La fascia oraria %s - %s si sovrappone alla disponibilità già registrata per il %s (%s - %s)",
                            candidate.startTime().format(TIME_FMT),
                            candidate.endTime().format(TIME_FMT),
                            existing.date().format(DATE_FMT),
                            existing.startTime().format(TIME_FMT),
                            existing.endTime().format(TIME_FMT)
                    ));
                }
            }

            for (int j = i + 1; j < candidateSlots.size(); j++) {
                if (candidate.overlapsWith(candidateSlots.get(j))) {
                    throw new IllegalArgumentException(
                            "Le fasce orarie selezionate contengono intervalli sovrapposti nella stessa data"
                    );
                }
            }
        }

        this.availabilities.addAll(candidateSlots);
    }

    /**
     * Removes all availability slots (both free and booked) whose end date/time is at or before {@code now}.
     *
     * @return true if at least one expired slot was removed
     */
    public boolean purgeExpiredAvailabilities(LocalDateTime now) {
        Objects.requireNonNull(now, "Il riferimento temporale è obbligatorio");
        return this.availabilities.removeIf(slot -> slot.isExpiredAt(now));
    }

    public void removeAvailability(UUID slotId) {
        AvailabilitySlot target = this.availabilities.stream()
                .filter(slot -> slot.id().equals(slotId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Fascia di disponibilità non trovata"));

        if (target.booked()) {
            throw new IllegalStateException("Non è possibile rimuovere una fascia oraria già assegnata");
        }
        this.availabilities.remove(target);
    }

    /**
     * US#9: l'erogatore dichiara le misure del catalogo che offre, sostituendo quelle precedenti.
     * Le fasce libere delle misure tolte vengono rimosse; una misura con fasce già assegnate
     * (appuntamenti accettati) non può essere tolta, per non lasciare appuntamenti senza misura (ADR-020).
     */
    public void declareOfferedMeasures(Set<UUID> measureIds) {
        Objects.requireNonNull(measureIds, "Le misure offerte sono obbligatorie");
        Set<UUID> removed = new HashSet<>(this.offeredMeasureIds);
        removed.removeAll(measureIds);
        if (removed.stream().anyMatch(bookedMeasureIds()::contains)) {
            throw new IllegalStateException(
                    "Non puoi togliere una misura per cui hai appuntamenti già fissati");
        }
        this.availabilities.removeIf(slot -> removed.contains(slot.measureId()));
        this.offeredMeasureIds.clear();
        this.offeredMeasureIds.addAll(measureIds);
    }

    /** US#9: misure per cui l'erogatore ha almeno una fascia già assegnata a un incarico. */
    public Set<UUID> bookedMeasureIds() {
        Set<UUID> booked = new HashSet<>();
        for (AvailabilitySlot slot : this.availabilities) {
            if (slot.booked()) {
                booked.add(slot.measureId());
            }
        }
        return booked;
    }

    /**
     * Books a whole free slot for the given assignment (ADR-020).
     */
    public void bookAvailability(UUID slotId, UUID assignmentId) {
        if (!this.active) {
            throw new IllegalStateException("Un erogatore non attivo non può ricevere prenotazioni");
        }
        AvailabilitySlot target = this.availabilities.stream()
                .filter(slot -> slot.id().equals(slotId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Fascia di disponibilità non trovata"));

        if (target.booked()) {
            throw new IllegalStateException("La fascia oraria selezionata è già stata assegnata");
        }
        this.availabilities.remove(target);
        this.availabilities.add(target.bookedBy(assignmentId));
    }

    /**
     * Frees the slot booked by the given assignment (ADR-020).
     * Does nothing when the assignment has not booked any slot of this recipient.
     *
     * @return true if a slot was released
     */
    public boolean releaseByAssignment(UUID assignmentId) {
        Optional<AvailabilitySlot> target = this.availabilities.stream()
                .filter(slot -> assignmentId.equals(slot.bookedByAssignmentId()))
                .findFirst();
        target.ifPresent(slot -> {
            this.availabilities.remove(slot);
            this.availabilities.add(slot.released());
        });
        return target.isPresent();
    }

    public void markTemporarilyUnavailable(boolean temporarilyUnavailable) {
        this.temporarilyUnavailable = temporarilyUnavailable;
    }

    public void markAssignmentLimitReached(boolean assignmentLimitReached) {
        this.assignmentLimitReached = assignmentLimitReached;
    }

    /**
     * Both OPT and OPERATORE are available for new requests only when active,
     * not temporarily unavailable, below their assignment limit, and with at least one unexpired free slot.
     */
    public boolean isAvailableForNewRequests() {
        if (!this.active || this.temporarilyUnavailable || this.assignmentLimitReached) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        return this.availabilities.stream()
                .anyMatch(slot -> !slot.isExpiredAt(now) && !slot.booked());
    }

    public String availabilityStatusLabel() {
        if (!this.active) {
            return "Non attivo";
        }
        if (this.temporarilyUnavailable) {
            return "Indisponibilità temporanea";
        }
        if (this.assignmentLimitReached) {
            return "Limite incarichi raggiunto";
        }
        LocalDateTime now = LocalDateTime.now();
        List<AvailabilitySlot> activeSlots = this.availabilities.stream()
                .filter(slot -> !slot.isExpiredAt(now))
                .toList();
        if (activeSlots.isEmpty()) {
            return "Nessuna fascia oraria";
        }
        if (activeSlots.stream().allMatch(AvailabilitySlot::booked)) {
            return "Tutte le fasce assegnate";
        }
        return "Disponibile";
    }

    public List<AvailabilitySlot> getSortedAvailabilities() {
        LocalDateTime now = LocalDateTime.now();
        return this.availabilities.stream()
                .filter(slot -> !slot.isExpiredAt(now))
                .sorted(Comparator.comparing(AvailabilitySlot::date)
                        .thenComparing(AvailabilitySlot::startTime))
                .toList();
    }

    public boolean matchesAvailability(UUID measureId,
                                       Boolean requiredAvailable,
                                       LocalDate date,
                                       LocalTime startTime,
                                       LocalTime endTime) {
        LocalDateTime now = LocalDateTime.now();
        boolean hasDateTimeFilter = (date != null || startTime != null || endTime != null);

        boolean hasFreeSlotForMeasure = (measureId == null)
                ? isAvailableForNewRequests()
                : isAvailableForNewRequests() && this.availabilities.stream()
                        .anyMatch(slot -> !slot.isExpiredAt(now) && !slot.booked() && slot.measureId().equals(measureId));

        if (requiredAvailable != null) {
            if (requiredAvailable && !hasFreeSlotForMeasure) {
                return false;
            }
            if (!requiredAvailable) {
                return !hasDateTimeFilter && !hasFreeSlotForMeasure;
            }
        }

        if (!hasDateTimeFilter) {
            return true;
        }

        if (!hasFreeSlotForMeasure) {
            return false;
        }

        return this.availabilities.stream()
                .anyMatch(slot -> !slot.isExpiredAt(now) && slot.covers(measureId, date, startTime, endTime));
    }

    public Recipient withOperatorePersonalDetails(String firstName,
                                                  String lastName,
                                                  String gender,
                                                  String taxCode,
                                                  String iban,
                                                  String contactEmail) {
        return withOperatorePersonalDetails(firstName, lastName, gender, taxCode, iban, contactEmail, this.phone);
    }

    public Recipient withOperatorePersonalDetails(String firstName,
                                                  String lastName,
                                                  String gender,
                                                  String taxCode,
                                                  String iban,
                                                  String contactEmail,
                                                  String phone) {
        return new Recipient(
                this.id,
                firstName + " " + lastName,
                this.type,
                this.operatorCategory,
                firstName,
                lastName,
                gender,
                this.birthPlace,
                this.birthDate,
                taxCode,
                iban,
                this.city,
                this.municipalityCode,
                this.address,
                contactEmail,
                phone,
                this.offeredMeasureIds,
                this.availabilities,
                this.temporarilyUnavailable,
                this.assignmentLimitReached,
                this.active,
                this.version
        );
    }

    public Recipient withOptPersonalDetails(String structureName,
                                            String taxCode,
                                            String city,
                                            String municipalityCode,
                                            String address,
                                            String contactEmail) {
        return withOptPersonalDetails(structureName, taxCode, city, municipalityCode, address, contactEmail, this.phone);
    }

    public Recipient withOptPersonalDetails(String structureName,
                                            String taxCode,
                                            String city,
                                            String municipalityCode,
                                            String address,
                                            String contactEmail,
                                            String phone) {
        return new Recipient(
                this.id,
                structureName,
                this.type,
                this.operatorCategory,
                this.firstName,
                this.lastName,
                this.gender,
                this.birthPlace,
                this.birthDate,
                taxCode,
                this.iban,
                city,
                municipalityCode,
                address,
                contactEmail,
                phone,
                this.offeredMeasureIds,
                this.availabilities,
                this.temporarilyUnavailable,
                this.assignmentLimitReached,
                this.active,
                this.version
        );
    }

    public Recipient withAdminOptUpdate(String structureName,
                                        String taxCode,
                                        String city,
                                        String municipalityCode,
                                        String address,
                                        String contactEmail) {
        return withAdminOptUpdate(structureName, taxCode, city, municipalityCode, address, contactEmail, this.phone);
    }

    public Recipient withAdminOptUpdate(String structureName,
                                        String taxCode,
                                        String city,
                                        String municipalityCode,
                                        String address,
                                        String contactEmail,
                                        String phone) {
        return new Recipient(
                this.id,
                structureName,
                RecipientType.OPT,
                null,
                null,
                null,
                null,
                null,
                null,
                taxCode,
                null,
                city,
                municipalityCode,
                address,
                contactEmail,
                phone,
                this.offeredMeasureIds,
                this.availabilities,
                this.temporarilyUnavailable,
                this.assignmentLimitReached,
                this.active,
                this.version
        );
    }

    public Recipient withAdminOperatoreUpdate(String displayName,
                                              OperatorCategory operatorCategory,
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
                                              String contactEmail) {
        return withAdminOperatoreUpdate(displayName, operatorCategory, firstName, lastName, gender,
                birthPlace, birthDate, taxCode, iban, city, municipalityCode, address, contactEmail, this.phone);
    }

    public Recipient withAdminOperatoreUpdate(String displayName,
                                              OperatorCategory operatorCategory,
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
                                              String contactEmail,
                                              String phone) {
        return new Recipient(
                this.id,
                displayName,
                RecipientType.OPERATORE,
                operatorCategory,
                firstName,
                lastName,
                gender,
                birthPlace,
                birthDate,
                taxCode,
                iban,
                city,
                municipalityCode,
                address,
                contactEmail,
                phone,
                this.offeredMeasureIds,
                this.availabilities,
                this.temporarilyUnavailable,
                this.assignmentLimitReached,
                this.active,
                this.version
        );
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public RecipientType getType() { return type; }
    public OperatorCategory getOperatorCategory() { return operatorCategory; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getGender() { return gender; }
    public String getBirthPlace() { return birthPlace; }
    public LocalDate getBirthDate() { return birthDate; }
    public String getTaxCode() { return taxCode; }
    public String getIban() { return iban; }
    public String getCity() { return city; }
    public String getMunicipalityCode() { return municipalityCode; }
    public String getAddress() { return address; }
    public String getContactEmail() { return contactEmail; }
    public String getPhone() { return phone; }
    public Set<UUID> getOfferedMeasureIds() { return Collections.unmodifiableSet(offeredMeasureIds); }
    public Set<AvailabilitySlot> getAvailabilities() { return Collections.unmodifiableSet(availabilities); }
    public boolean isTemporarilyUnavailable() { return temporarilyUnavailable; }
    public boolean isAssignmentLimitReached() { return assignmentLimitReached; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
}
