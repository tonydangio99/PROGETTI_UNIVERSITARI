package it.unina.picus.requests.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * ADR-035: scadenza automatica degli incarichi proposti senza risposta dell'erogatore.
 */
class ServiceRequestExpirationTest {

    private static final Instant T0 = Instant.parse("2026-12-09T08:00:00Z");
    private static final Duration TIMEOUT = Duration.ofHours(72);

    private final UUID firstProvider = UUID.randomUUID();
    private final UUID secondProvider = UUID.randomUUID();
    private ServiceRequest request;

    @BeforeEach
    void newRequest() {
        request = ServiceRequest.submit(UUID.randomUUID(), UUID.randomUUID(), BeneficiaryType.PERSONA, null, T0);
    }

    @Test
    void proposedAssignmentExpiresOnlyAtOrAfterTimeout() {
        Instant proposedAt = T0.plusSeconds(60);
        Assignment assignment = request.assignTo(firstProvider, proposedAt);

        assertThat(assignment.isExpiredAt(proposedAt.plus(Duration.ofHours(71)), TIMEOUT)).isFalse();
        assertThat(assignment.isExpiredAt(proposedAt.plus(TIMEOUT), TIMEOUT)).isTrue();
        assertThat(assignment.isExpiredAt(proposedAt.plus(TIMEOUT).plusSeconds(1), TIMEOUT)).isTrue();
    }

    @Test
    void expiringAssignmentMarksItScadutoAndMakesRequestAssignableAgain() {
        Instant proposedAt = T0.plusSeconds(60);
        Assignment first = request.assignTo(firstProvider, proposedAt);
        Instant expiredAt = proposedAt.plus(TIMEOUT);

        request.expireAssignment(first.getId(), "Incarico scaduto per mancata risposta entro 72 ore", expiredAt);

        assertThat(first.getStatus()).isEqualTo(AssignmentStatus.SCADUTO);
        assertThat(first.getProviderReason()).isEqualTo("Incarico scaduto per mancata risposta entro 72 ore");
        assertThat(first.getClosedAt()).isEqualTo(expiredAt);
        assertThat(first.isActive()).isFalse();

        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_ATTESA);
        assertThat(request.isAssignable()).isTrue();
        assertThat(request.isAwaitingReassignment()).isTrue();
        assertThat(request.isAwaitingReassignmentAfterRenounce()).isFalse();

        Assignment second = request.assignTo(secondProvider, expiredAt.plusSeconds(60));
        assertThat(second.getStatus()).isEqualTo(AssignmentStatus.PROPOSTO);
        assertThat(request.getAssignments()).extracting(Assignment::getStatus)
                .containsExactly(AssignmentStatus.SCADUTO, AssignmentStatus.PROPOSTO);
    }

    @Test
    void cannotExpireAlreadyDeclinedAssignment() {
        Assignment first = request.assignTo(firstProvider, T0.plusSeconds(60));
        request.declineAssignment(first.getId(), "Indisponibile", T0.plusSeconds(120));

        assertThat(first.isExpiredAt(T0.plus(Duration.ofHours(100)), TIMEOUT)).isFalse();
        assertThatThrownBy(() -> request.expireAssignment(first.getId(), "Scaduto", T0.plus(Duration.ofHours(100))))
                .isInstanceOf(IllegalStateException.class);
    }
}
