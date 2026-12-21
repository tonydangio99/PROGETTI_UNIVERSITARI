package it.unina.picus.organizations;

import it.unina.picus.organizations.api.AvailabilityReservationService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.AvailabilitySlot;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Booking and releasing slots through the command API of organizations (ADR-020). */
@SpringBootTest
@Transactional
class AvailabilityReservationIntegrationTest {

    @Autowired
    private AvailabilityReservationService reservations;

    @Autowired
    private RecipientRepository recipients;

    @Autowired
    private EntityManager entityManager;

    private UUID recipientId;
    private UUID slotId;

    @BeforeEach
    void setUp() {
        UUID measureId = UUID.randomUUID();
        AvailabilitySlot slot = AvailabilitySlot.create(
                measureId, LocalDate.now().plusDays(1), LocalTime.of(9, 0), LocalTime.of(10, 0));
        recipientId = UUID.randomUUID();
        slotId = slot.id();
        recipients.save(new Recipient(recipientId, "Operatore Test", RecipientType.OPERATORE, "Napoli (NA)",
                "operatore@test.it", null, Set.of(measureId), Set.of(slot), true));
    }

    private AvailabilitySlot storedSlot() {
        return recipients.findById(recipientId).orElseThrow().getAvailabilities().iterator().next();
    }

    @Test
    void reserveThenReleaseByAssignment() {
        UUID assignmentId = UUID.randomUUID();

        reservations.reserve(recipientId, slotId, assignmentId);
        assertThat(storedSlot().bookedByAssignmentId()).isEqualTo(assignmentId);

        reservations.release(assignmentId);
        assertThat(storedSlot().booked()).isFalse();
    }

    @Test
    void theSameSlotCannotBeReservedTwice() {
        reservations.reserve(recipientId, slotId, UUID.randomUUID());

        assertThatThrownBy(() -> reservations.reserve(recipientId, slotId, UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void reservingForAnUnknownRecipientFails() {
        assertThatThrownBy(() -> reservations.reserve(UUID.randomUUID(), slotId, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void releasingAnAssignmentThatBookedNothingDoesNothing() {
        UUID assignmentId = UUID.randomUUID();
        reservations.reserve(recipientId, slotId, assignmentId);

        assertThatCode(() -> reservations.release(UUID.randomUUID())).doesNotThrowAnyException();
        assertThat(storedSlot().bookedByAssignmentId()).isEqualTo(assignmentId);
    }

    @Test
    void aStaleCopyOfTheRecipientCannotBeSaved() {
        entityManager.flush();
        entityManager.clear();
        Recipient first = recipients.findById(recipientId).orElseThrow();
        Recipient stale = recipients.findById(recipientId).orElseThrow();

        first.bookAvailability(slotId, UUID.randomUUID());
        recipients.save(first);
        entityManager.flush();

        stale.markTemporarilyUnavailable(true);
        assertThatThrownBy(() -> {
            recipients.save(stale);
            entityManager.flush();
        }).isInstanceOfAny(ObjectOptimisticLockingFailureException.class, OptimisticLockException.class);
    }
}