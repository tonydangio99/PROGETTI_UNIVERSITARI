package it.unina.picus.organizations.infrastructure;

import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.shared.crypto.DataEncryptor;
import it.unina.picus.shared.crypto.EncryptedStringConverter;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// DataEncryptor/EncryptedStringConverter are imported because this slice does read and write
// recipients: without them there is no bean for Hibernate to convert the encrypted columns with.
@DataJpaTest
@Import({JpaRecipientRepository.class, DataEncryptor.class, EncryptedStringConverter.class})
class JpaRecipientRepositoryTest {

    private static final UUID PSICOLOGICO = UUID.randomUUID();
    private static final UUID LEGALE = UUID.randomUUID();

    @Autowired JpaRecipientRepository recipients;
    @Autowired TestEntityManager em;

    private Recipient recipient(String name, Set<UUID> measures, boolean active) {
        return new Recipient(UUID.randomUUID(), name, RecipientType.OPT, "Napoli (NA)",
                "info@opt.it", "081-0000000", measures, active);
    }

    @Test
    void listsOnlyActiveRecipientsOrderedByName() {
        recipients.save(recipient("Zeta", Set.of(), true));
        recipients.save(recipient("Alfa", Set.of(), true));
        recipients.save(recipient("Disattivata", Set.of(), false));

        assertThat(recipients.findAllActive())
                .extracting(Recipient::getName)
                .containsExactly("Alfa", "Zeta");
    }

    @Test
    void findsActiveRecipientsOfferingAMeasure() {
        recipients.save(recipient("Psicologi", Set.of(PSICOLOGICO), true));
        recipients.save(recipient("Avvocati", Set.of(LEGALE), true));
        recipients.save(recipient("Psicologi disattivati", Set.of(PSICOLOGICO), false));

        assertThat(recipients.findActiveByOfferedMeasureId(PSICOLOGICO))
                .extracting(Recipient::getName)
                .containsExactly("Psicologi");
    }

    @Test
    void findsRecipientsByIdIncludingDeactivatedOnes() {
        Recipient active = recipient("Attiva", Set.of(), true);
        Recipient deactivated = recipient("Disattivata", Set.of(), false);
        recipients.save(active);
        recipients.save(deactivated);
        recipients.save(recipient("Non richiesta", Set.of(), true));

        assertThat(recipients.findAllByIds(Set.of(active.getId(), deactivated.getId(), UUID.randomUUID())))
                .extracting(Recipient::getName)
                .containsExactlyInAnyOrder("Attiva", "Disattivata");
    }

    @Test
    void keepsAllFieldsOfARecipient() {
        Recipient saved = recipient("Caritas", Set.of(PSICOLOGICO, LEGALE), true);
        recipients.save(saved);

        Recipient loaded = recipients.findById(saved.getId()).orElseThrow();

        assertThat(loaded.getCity()).isEqualTo("Napoli (NA)");
        assertThat(loaded.getContactEmail()).isEqualTo("info@opt.it");
        assertThat(loaded.getOfferedMeasureIds()).containsExactlyInAnyOrder(PSICOLOGICO, LEGALE);
        assertThat(loaded.isActive()).isTrue();
    }

    @Test
    void theDatabaseRejectsTheSameMeasureTwiceForARecipient() {
        Recipient saved = recipient("Caritas", Set.of(PSICOLOGICO), true);
        recipients.save(saved);
        em.flush();

        assertThatThrownBy(() -> insertOfferedMeasure(saved.getId(), PSICOLOGICO))
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void theDatabaseRejectsAnOfferedMeasureWithoutId() {
        Recipient saved = recipient("Caritas", Set.of(), true);
        recipients.save(saved);
        em.flush();

        assertThatThrownBy(() -> insertOfferedMeasure(saved.getId(), null))
                .isInstanceOf(PersistenceException.class);
    }

    // QS#33 / ADR-027: a dump must show only ciphertext in the personal columns, while the
    // application reads the clear values back. Plain SQL on purpose: it bypasses the JPA
    // converter, exactly like someone reading a backup file.
    @Test
    void personalFieldsAreEncryptedInTheDatabaseRowAndRoundTripInClear() {
        Recipient saved = operatorWithPersonalData();
        recipients.save(saved);
        em.flush();
        em.clear();

        Object[] row = (Object[]) em.getEntityManager()
                .createNativeQuery("select name, first_name, last_name, gender, birth_place,"
                        + " birth_date, tax_code, iban, phone, address"
                        + " from recipients where id = ?")
                .setParameter(1, saved.getId())
                .getSingleResult();

        List<String> storedValues = Arrays.stream(row)
                .map(value -> (String) value).toList();
        assertThat(storedValues).allMatch(value -> value.startsWith("v1:"));
        assertThat(storedValues).noneMatch(value -> value.contains("SegretissimoPrimo")
                || value.contains("SegretissimoCognome")
                || value.contains("PaeseSegreto12345")
                || value.contains("RSSMRA80A01F839W")
                || value.contains("IT60X1234567890123456789012")
                || value.contains("1980-01-01")
                || value.contains("Segreta 99"));

        Recipient loaded = recipients.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getName()).isEqualTo("SegretissimoPrimo SegretissimoCognome");
        assertThat(loaded.getFirstName()).isEqualTo("SegretissimoPrimo");
        assertThat(loaded.getLastName()).isEqualTo("SegretissimoCognome");
        assertThat(loaded.getGender()).isEqualTo("F");
        assertThat(loaded.getBirthPlace()).isEqualTo("PaeseSegreto12345");
        assertThat(loaded.getBirthDate()).isEqualTo(LocalDate.of(1980, 1, 1));
        assertThat(loaded.getTaxCode()).isEqualTo("RSSMRA80A01F839W");
        assertThat(loaded.getIban()).isEqualTo("IT60X1234567890123456789012");
        assertThat(loaded.getPhone()).isEqualTo("+39-333-000111222");
        assertThat(loaded.getAddress()).isEqualTo("Via Segreta 99");
    }

    // The duplicate-tax-code check cannot be a SQL equality on ciphertext (random IV, ADR-027):
    // it must still find the same code, ignoring case, and must ignore the owner itself on update.
    @Test
    void taxCodeDuplicationCheckWorksOnTheEncryptedColumn() {
        Recipient saved = operatorWithPersonalData();
        recipients.save(saved);
        em.flush();

        assertThat(recipients.existsByTaxCode("rssmra80a01f839w", null)).isTrue();
        assertThat(recipients.existsByTaxCode("RSSMRA80A01F839W", saved.getId())).isFalse();
        assertThat(recipients.existsByTaxCode("VRDLGI85M01F839A", null)).isFalse();
    }

    private Recipient operatorWithPersonalData() {
        return new Recipient(UUID.randomUUID(), "SegretissimoPrimo SegretissimoCognome",
                RecipientType.OPERATORE, OperatorCategory.INTERNO_BANCO,
                "SegretissimoPrimo", "SegretissimoCognome", "F", "PaeseSegreto12345",
                LocalDate.of(1980, 1, 1), "RSSMRA80A01F839W", "IT60X1234567890123456789012",
                "Napoli (NA)", "063049", "Via Segreta 99", "segreto@operatore.it",
                "+39-333-000111222", Set.of(), Set.of(), false, false, true, null);
    }

    // Plain SQL on purpose: the Java Set already avoids duplicates, here we check the table itself.
    private void insertOfferedMeasure(UUID recipientId, UUID measureId) {
        em.getEntityManager()
                .createNativeQuery("insert into recipient_offered_measures (recipient_id, measure_id) values (?, ?)")
                .setParameter(1, recipientId)
                .setParameter(2, measureId)
                .executeUpdate();
    }
}
