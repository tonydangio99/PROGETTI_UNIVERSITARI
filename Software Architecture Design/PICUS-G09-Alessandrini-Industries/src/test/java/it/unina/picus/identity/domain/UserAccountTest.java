package it.unina.picus.identity.domain;

import it.unina.picus.identity.api.Role;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UserAccountTest {

    private static final Instant T0 = Instant.parse("2026-11-18T10:00:00Z");

    private static UserAccount account() {
        return new UserAccount(UUID.randomUUID(), "opt@example.org", "hash", Role.OPT, true);
    }

    private static void fail(UserAccount user, int times, Instant at) {
        for (int i = 0; i < times; i++) {
            user.registerFailedAttempt(at);
        }
    }

    @Test
    void locksAfterMaxFailedAttemptsForLockDuration() {
        UserAccount user = account();

        fail(user, UserAccount.MAX_FAILED_ATTEMPTS - 1, T0);
        assertThat(user.isLocked(T0)).isFalse();

        user.registerFailedAttempt(T0);
        Duration lock = Duration.ofMinutes(UserAccount.LOCK_DURATION_MINUTES);
        assertThat(user.getLockedUntil()).isEqualTo(T0.plus(lock));
        assertThat(user.isLocked(T0.plus(lock).minusSeconds(1))).isTrue();
        assertThat(user.isLocked(T0.plus(lock))).isFalse();
    }

    @Test
    void failedAttemptAfterLockExpiredStartsCountingAgain() {
        UserAccount user = account();
        fail(user, UserAccount.MAX_FAILED_ATTEMPTS, T0);

        Instant afterLock = T0.plus(Duration.ofMinutes(UserAccount.LOCK_DURATION_MINUTES));
        user.registerFailedAttempt(afterLock);

        assertThat(user.getFailedAttempts()).isEqualTo(1);
        assertThat(user.getLockedUntil()).isNull();
    }
}
