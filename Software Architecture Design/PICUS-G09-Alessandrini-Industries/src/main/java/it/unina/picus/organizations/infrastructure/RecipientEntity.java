package it.unina.picus.organizations.infrastructure;

import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.shared.crypto.EncryptedStringConverter;
import jakarta.persistence.*;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "recipients")
public class RecipientEntity {

    @Id
    private UUID id;

    // Personal data encrypted at rest (ADR-027, QS#33): in a database dump or backup these columns
    // hold only AES-256-GCM ciphertext ("v1:..."), readable only with PICUS_DATA_KEY, kept outside
    // the database. The converter is per-column and cannot look at `type`, so `name` is encrypted
    // too: for an OPERATORE it is the display name (firstName + " " + lastName, a copy of the two
    // encrypted columns below), for an OPT it is the structure name. Encrypting the OPT name as
    // well is over-protection, but not encrypting it would leak every operator's full name.
    // Dates are stored as ISO strings (like QuarterlyReportEntity.birthDate): the converter
    // only encrypts text, and JpaRecipientRepository converts LocalDate <-> String.
    // Deliberately NOT encrypted, per ADR-027: contactEmail/city/municipalityCode (the login
    // email and the work municipality stay in clear, as in identity.UserAccount).
    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "name", length = 512, nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RecipientType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "operator_category")
    private OperatorCategory operatorCategory;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "first_name", length = 512)
    private String firstName;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "last_name", length = 512)
    private String lastName;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "gender", length = 512)
    private String gender;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "birth_place", length = 512)
    private String birthPlace;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "birth_date", length = 512)
    private String birthDate;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "tax_code", length = 512)
    private String taxCode;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "iban", length = 512)
    private String iban;

    @Column(nullable = false)
    private String city;

    @Column(name = "municipality_code", length = 10)
    private String municipalityCode;

    // Address of the sede/domicile entered by the Banco: personal data of the profile,
    // encrypted like the other Recipient fields (ADR-027). No SQL filters on it.
    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "address", length = 512)
    private String address;

    @Column(nullable = false)
    private String contactEmail;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "phone", length = 512)
    private String phone;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "recipient_offered_measures", joinColumns = @JoinColumn(name = "recipient_id"))
    @Column(name = "measure_id", nullable = false)
    private Set<UUID> offeredMeasureIds = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "recipient_availabilities", joinColumns = @JoinColumn(name = "recipient_id"))
    private Set<AvailabilityEmbeddable> availabilities = new HashSet<>();

    @Column(nullable = false)
    private boolean temporarilyUnavailable;

    @Column(nullable = false)
    private boolean assignmentLimitReached;

    @Column(nullable = false)
    private boolean active;

    /** Optimistic locking: two concurrent bookings of the same recipient cannot both succeed (ADR-020). */
    @Version
    private Long version;

    protected RecipientEntity() {}

    public RecipientEntity(UUID id, String name, RecipientType type, String city,
                           String contactEmail, String phone, Set<UUID> offeredMeasureIds, boolean active) {
        this(id, name, type, city, null, contactEmail, phone, offeredMeasureIds, Set.of(), false, false, active, null);
    }

    public RecipientEntity(UUID id, String name, RecipientType type, String city,
                           String contactEmail, String phone, Set<UUID> offeredMeasureIds,
                           Set<AvailabilityEmbeddable> availabilities, boolean active) {
        this(id, name, type, city, null, contactEmail, phone, offeredMeasureIds, availabilities, false, false, active, null);
    }

    public RecipientEntity(UUID id, String name, RecipientType type, String city,
                           String contactEmail, String phone, Set<UUID> offeredMeasureIds,
                           Set<AvailabilityEmbeddable> availabilities,
                           boolean temporarilyUnavailable, boolean assignmentLimitReached, boolean active) {
        this(id, name, type, city, null, contactEmail, phone, offeredMeasureIds, availabilities,
                temporarilyUnavailable, assignmentLimitReached, active, null);
    }

    public RecipientEntity(UUID id, String name, RecipientType type, String city,
                           String contactEmail, String phone, Set<UUID> offeredMeasureIds,
                           Set<AvailabilityEmbeddable> availabilities,
                           boolean temporarilyUnavailable, boolean assignmentLimitReached, boolean active,
                           Long version) {
        this(id, name, type, city, null, contactEmail, phone, offeredMeasureIds, availabilities,
                temporarilyUnavailable, assignmentLimitReached, active, version);
    }

    public RecipientEntity(UUID id, String name, RecipientType type, String city, String municipalityCode,
                           String contactEmail, String phone, Set<UUID> offeredMeasureIds,
                           Set<AvailabilityEmbeddable> availabilities,
                           boolean temporarilyUnavailable, boolean assignmentLimitReached, boolean active,
                           Long version) {
        this(id, name, type, null, null, null, null, null, null, null, null,
                city, municipalityCode, contactEmail, phone, offeredMeasureIds, availabilities,
                temporarilyUnavailable, assignmentLimitReached, active, version);
    }

    public RecipientEntity(UUID id,
                           String name,
                           RecipientType type,
                           OperatorCategory operatorCategory,
                           String firstName,
                           String lastName,
                           String gender,
                           String birthPlace,
                           String birthDate,
                           String taxCode,
                           String iban,
                           String city,
                           String municipalityCode,
                           String contactEmail,
                           String phone,
                           Set<UUID> offeredMeasureIds,
                           Set<AvailabilityEmbeddable> availabilities,
                           boolean temporarilyUnavailable,
                           boolean assignmentLimitReached,
                           boolean active,
                           Long version) {
        this(id, name, type, operatorCategory, firstName, lastName, gender, birthPlace, birthDate,
                taxCode, iban, city, municipalityCode, null, contactEmail, phone,
                offeredMeasureIds, availabilities, temporarilyUnavailable, assignmentLimitReached, active, version);
    }

    public RecipientEntity(UUID id,
                           String name,
                           RecipientType type,
                           OperatorCategory operatorCategory,
                           String firstName,
                           String lastName,
                           String gender,
                           String birthPlace,
                           String birthDate,
                           String taxCode,
                           String iban,
                           String city,
                           String municipalityCode,
                           String address,
                           String contactEmail,
                           String phone,
                           Set<UUID> offeredMeasureIds,
                           Set<AvailabilityEmbeddable> availabilities,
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
        this.municipalityCode = municipalityCode;
        this.address = address;
        this.contactEmail = contactEmail;
        this.phone = phone;
        this.offeredMeasureIds = new HashSet<>(offeredMeasureIds != null ? offeredMeasureIds : Set.of());
        this.availabilities = new HashSet<>(availabilities != null ? availabilities : Set.of());
        this.temporarilyUnavailable = temporarilyUnavailable;
        this.assignmentLimitReached = assignmentLimitReached;
        this.active = active;
        this.version = version;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public RecipientType getType() { return type; }
    public OperatorCategory getOperatorCategory() { return operatorCategory; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getGender() { return gender; }
    public String getBirthPlace() { return birthPlace; }
    public String getBirthDate() { return birthDate; }
    public String getTaxCode() { return taxCode; }
    public String getIban() { return iban; }
    public String getCity() { return city; }
    public String getMunicipalityCode() { return municipalityCode; }
    public String getAddress() { return address; }
    public String getContactEmail() { return contactEmail; }
    public String getPhone() { return phone; }
    public Set<UUID> getOfferedMeasureIds() { return offeredMeasureIds; }
    public Set<AvailabilityEmbeddable> getAvailabilities() { return availabilities; }
    public boolean isTemporarilyUnavailable() { return temporarilyUnavailable; }
    public boolean isAssignmentLimitReached() { return assignmentLimitReached; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
}
