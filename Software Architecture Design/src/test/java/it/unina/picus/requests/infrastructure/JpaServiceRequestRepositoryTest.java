package it.unina.picus.requests.infrastructure;

import it.unina.picus.requests.domain.AppointmentDetails;
import it.unina.picus.requests.domain.Assignment;
import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.RequestStatus;
import it.unina.picus.requests.domain.ServiceRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(JpaServiceRequestRepository.class)
class JpaServiceRequestRepositoryTest {

    @Autowired JpaServiceRequestRepository repository;
    @Autowired SpringDataServiceRequestRepository springData;

    @Test
    void persistsRequestAssignmentsAndCountsForBadges() {
        UUID requester = UUID.randomUUID();
        UUID provider = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-11-25T10:00:00Z");

        ServiceRequest req = ServiceRequest.submit(requester, UUID.randomUUID(), BeneficiaryType.NUCLEO, 3, t0);
        Assignment assignment = req.assignTo(provider, t0.plusSeconds(60));
        repository.save(req);
        springData.flush();

        assertThat(repository.countUnseenByRequesterId(requester)).isEqualTo(0L);
        assertThat(repository.countAssignmentsByProviderIdAndStatus(provider, AssignmentStatus.PROPOSTO))
                .isEqualTo(1L);
        assertThat(repository.existsAssignmentById(assignment.getId())).isTrue();

        ServiceRequest loadedForProvider = repository
                .findByAssignmentIdAndProviderId(assignment.getId(), provider)
                .orElseThrow();
        loadedForProvider.acceptAssignment(
                assignment.getId(),
                AppointmentDetails.inPerson(
                        LocalDate.of(2026, 12, 1), LocalTime.of(10, 0), LocalTime.of(11, 0),
                        "Via Napoli 1", "Referente"),
                t0.plusSeconds(120));
        repository.save(loadedForProvider);
        springData.flush();

        assertThat(repository.countAssignmentsByProviderIdAndStatus(provider, AssignmentStatus.PROPOSTO))
                .isEqualTo(0L);
        assertThat(repository.countUnseenByRequesterId(requester)).isEqualTo(1L);

        ServiceRequest reloaded = repository.findByIdAndRequesterId(req.getId(), requester).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(RequestStatus.PROGRAMMATA);
        assertThat(reloaded.acceptedAppointment()).isPresent();
    }

    @Test
    void findAllOrderByCreatedAtDescReturnsEveryRequesterNewestFirst() {
        UUID optA = UUID.randomUUID();
        UUID optB = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-11-25T10:00:00Z");

        ServiceRequest oldest = ServiceRequest.submit(optA, UUID.randomUUID(), BeneficiaryType.PERSONA, null, t0);
        ServiceRequest newest = ServiceRequest.submit(optB, UUID.randomUUID(), BeneficiaryType.NUCLEO, 2, t0.plusSeconds(120));
        ServiceRequest middle = ServiceRequest.submit(optA, UUID.randomUUID(), BeneficiaryType.PERSONA, null, t0.plusSeconds(60));
        repository.save(oldest);
        repository.save(newest);
        repository.save(middle);
        springData.flush();

        assertThat(repository.findAllOrderByCreatedAtDesc())
                .extracting(ServiceRequest::getId)
                .containsExactly(newest.getId(), middle.getId(), oldest.getId());
    }

    @Test
    void countsPendingRequestsWithoutActiveAssignmentForBancoBadge() {
        UUID opt = UUID.randomUUID();
        UUID provider = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-11-25T10:00:00Z");

        // Counted: waiting and never proposed.
        repository.save(ServiceRequest.submit(opt, UUID.randomUUID(), BeneficiaryType.PERSONA, null, t0));

        // Counted: waiting, the only provider declined (ADR-017: the request stays IN_ATTESA).
        ServiceRequest declined = ServiceRequest.submit(opt, UUID.randomUUID(), BeneficiaryType.PERSONA, null, t0);
        Assignment declinedAssignment = declined.assignTo(provider, t0.plusSeconds(10));
        declined.declineAssignment(declinedAssignment.getId(), "Sede al completo", t0.plusSeconds(20));
        repository.save(declined);

        // Not counted: waiting but already proposed to a provider.
        ServiceRequest proposed = ServiceRequest.submit(opt, UUID.randomUUID(), BeneficiaryType.PERSONA, null, t0);
        proposed.assignTo(provider, t0.plusSeconds(10));
        repository.save(proposed);

        // Not counted: no longer waiting.
        ServiceRequest rejected = ServiceRequest.submit(opt, UUID.randomUUID(), BeneficiaryType.PERSONA, null, t0);
        rejected.reject("Misura non erogabile sul territorio", t0.plusSeconds(10));
        repository.save(rejected);
        springData.flush();

        assertThat(repository.countPendingWithoutActiveAssignment()).isEqualTo(2L);
    }

    @Test
    void enforcesOptimisticLockingWithVersionOnConcurrentModification() {
        UUID requester = UUID.randomUUID();
        UUID provider = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-11-25T10:00:00Z");

        ServiceRequest req = ServiceRequest.submit(requester, UUID.randomUUID(), BeneficiaryType.PERSONA, null,
                "Dettaglio di prova per persistenza", t0);
        Assignment assignment = req.assignTo(provider, t0.plusSeconds(30));
        repository.save(req);
        springData.flush();

        ServiceRequest firstCopy = repository.findById(req.getId()).orElseThrow();
        assertThat(firstCopy.getDetails()).isEqualTo("Dettaglio di prova per persistenza");
        ServiceRequest staleCopy = repository.findById(req.getId()).orElseThrow();

        firstCopy.cancel(t0.plusSeconds(60));
        repository.save(firstCopy);
        springData.flush();

        staleCopy.declineAssignment(assignment.getId(), "Sede al completo", t0.plusSeconds(70));
        assertThatThrownBy(() -> {
            repository.save(staleCopy);
            springData.flush();
        }).isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}
