package it.unina.picus.audit;

import it.unina.picus.audit.api.AuditAction;
import it.unina.picus.audit.api.AuditEvent;
import it.unina.picus.audit.api.AuditLog;
import it.unina.picus.audit.api.AuditOutcome;
import it.unina.picus.audit.domain.AuditEventRepository;
import it.unina.picus.mail.api.MailService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * ADR-029: registro di audit append-only e avviso dopo 5 accessi negati in 10 minuti (QS#28).
 * Non è {@code @Transactional}: gli eventi si salvano in transazioni proprie ({@code REQUIRES_NEW}),
 * come in esercizio. Ogni test usa un utente nuovo, quindi gli eventi degli altri test non contano.
 */
@SpringBootTest
class AuditLogIntegrationTest {

    @Autowired AuditLog auditLog;
    @Autowired AuditEventRepository events;
    @MockitoBean MailService mailService;

    @Value("${picus.security.alert-email}") String alertEmail;

    private static AuditEvent deniedNow(UUID actorId) {
        return AuditEvent.accessDenied(actorId, "COMMUNICATION", UUID.randomUUID());
    }

    private long count(UUID actorId, AuditAction action) {
        return events.findByActor(actorId).stream().filter(e -> e.action() == action).count();
    }

    @Test
    @DisplayName("ADR-029: 10 accessi negati concorrenti dello stesso utente producono un solo avviso e una sola email")
    void concurrentAttemptsSendASingleAlert() throws Exception {
        UUID attacker = UUID.randomUUID();
        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                tasks.add(pool.submit(() -> {
                    start.await();
                    auditLog.record(deniedNow(attacker));
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> task : tasks) {
                task.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(count(attacker, AuditAction.ACCESS_DENIED)).isEqualTo(threads);
        assertThat(count(attacker, AuditAction.SECURITY_ALERT_SENT)).isEqualTo(1);
        verify(mailService, times(1)).send(eq(alertEmail), eq("security-alert"),
                argThat((Map<String, Object> model) -> attacker.toString().equals(model.get("actorId"))));
    }

    @Test
    @DisplayName("ADR-029: l'avviso riguarda l'utente che ha fatto i tentativi, non gli altri")
    void attemptsOfDifferentUsersAreCountedSeparately() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            auditLog.record(deniedNow(first));
            auditLog.record(deniedNow(second));
        }

        assertThat(count(first, AuditAction.SECURITY_ALERT_SENT)).isZero();
        assertThat(count(second, AuditAction.SECURITY_ALERT_SENT)).isZero();
        verify(mailService, times(0)).send(any(), eq("security-alert"), anyMap());
    }

    @Test
    @DisplayName("ADR-029: passati 10 minuti dall'ultimo avviso, una nuova serie di tentativi manda un nuovo avviso")
    void aNewBurstAfterTheWindowSendsANewAlert() {
        UUID attacker = UUID.randomUUID();
        auditLog.record(AuditEvent.securityAlertSent(attacker, Instant.now().minus(11, ChronoUnit.MINUTES)));

        for (int i = 0; i < 5; i++) {
            auditLog.record(deniedNow(attacker));
        }

        assertThat(count(attacker, AuditAction.SECURITY_ALERT_SENT)).isEqualTo(2);
        verify(mailService, times(1)).send(eq(alertEmail), eq("security-alert"), anyMap());
    }

    @Test
    @DisplayName("ADR-029: se l'email non parte l'avviso resta registrato e il chiamante non riceve errori")
    void aMailFailureDoesNotLoseTheAlert() {
        UUID attacker = UUID.randomUUID();
        doThrow(new IllegalStateException("SMTP non raggiungibile"))
                .when(mailService).send(any(), eq("security-alert"), anyMap());

        assertThatCode(() -> {
            for (int i = 0; i < 5; i++) {
                auditLog.record(deniedNow(attacker));
            }
        }).doesNotThrowAnyException();

        assertThat(count(attacker, AuditAction.ACCESS_DENIED)).isEqualTo(5);
        assertThat(count(attacker, AuditAction.SECURITY_ALERT_SENT)).isEqualTo(1);
    }

    @Test
    @DisplayName("ADR-029: l'evento contiene solo identificativi ed esito")
    void theEventKeepsOnlyIdentifiers() {
        UUID attacker = UUID.randomUUID();
        UUID resource = UUID.randomUUID();

        auditLog.record(AuditEvent.accessDenied(attacker, "QUARTERLY_REPORT", resource));

        List<AuditEvent> saved = events.findByActor(attacker);
        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).resourceType()).isEqualTo("QUARTERLY_REPORT");
        assertThat(saved.get(0).resourceId()).isEqualTo(resource);
        assertThat(saved.get(0).outcome()).isEqualTo(AuditOutcome.DENIED);
    }
}
