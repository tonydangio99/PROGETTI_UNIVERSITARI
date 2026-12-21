package it.unina.picus.audit.application;

import it.unina.picus.audit.api.AuditAction;
import it.unina.picus.audit.api.AuditEvent;
import it.unina.picus.audit.api.AuditLog;
import it.unina.picus.audit.domain.AuditEventRepository;
import it.unina.picus.mail.api.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Registro di audit append-only e avviso dopo tentativi ripetuti (ADR-029, QS#28).
 * <p>
 * Ogni evento si salva in una transazione {@code REQUIRES_NEW}, indipendente da quella del chiamante,
 * che di solito viene annullata dalla {@code NotFoundException} del 404 uniforme (ADR-012).
 * Dopo un {@code ACCESS_DENIED}, se l'utente ne ha almeno 5 negli ultimi 10 minuti e non ha già avuto
 * un avviso nello stesso intervallo, si registra {@code SECURITY_ALERT_SENT} e, al commit, parte
 * un'email all'indirizzo {@code picus.security.alert-email}.
 * <p>
 * Il controllo della soglia è serializzato per utente: il lock resta preso fino al commit, così due
 * richieste concorrenti dello stesso utente non possono inviare due avvisi. Il lock è nella JVM, che basta
 * per il monolite eseguito in una sola istanza (ADR-001).
 */
@Service
public class AuditService implements AuditLog {

    static final int ALERT_THRESHOLD = 5;
    static final Duration ALERT_WINDOW = Duration.ofMinutes(10);
    static final String ALERT_MAIL_TEMPLATE = "security-alert";

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Europe/Rome");
    private static final int LOCK_STRIPES = 64;

    private final Object[] locks = new Object[LOCK_STRIPES];
    private final AuditEventRepository events;
    private final TransactionTemplate requiresNew;
    private final ObjectProvider<MailService> mailServiceProvider;
    private final String alertEmail;

    public AuditService(AuditEventRepository events,
                        PlatformTransactionManager transactionManager,
                        ObjectProvider<MailService> mailServiceProvider,
                        @Value("${picus.security.alert-email:}") String alertEmail) {
        for (int i = 0; i < LOCK_STRIPES; i++) {
            locks[i] = new Object();
        }
        this.events = events;
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.mailServiceProvider = mailServiceProvider;
        this.alertEmail = alertEmail == null ? "" : alertEmail.trim();
    }

    @Override
    public void record(AuditEvent event) {
        Objects.requireNonNull(event, "L'evento di audit è obbligatorio");
        try {
            synchronized (lockFor(event.actorId())) {
                requiresNew.executeWithoutResult(status -> {
                    events.append(event);
                    if (event.action() == AuditAction.ACCESS_DENIED) {
                        alertIfRepeated(event.actorId());
                    }
                });
            }
        } catch (RuntimeException ex) {
            // Un errore del registro non deve trasformare il 404 uniforme in un 500 (ADR-012):
            // l'evento resta comunque nel WARN del log applicativo scritto dal chiamante.
            log.error("AUDIT_WRITE_FAILED | actorId={} | action={} | resourceType={} | resourceId={}",
                    event.actorId(), event.action(), event.resourceType(), event.resourceId(), ex);
        }
    }

    /** Ultimi avvisi di sicurezza, dal più recente, per la pagina /banco/sicurezza. */
    @Transactional(readOnly = true)
    public List<SecurityAlertView> latestAlerts() {
        return events.findLatestByAction(AuditAction.SECURITY_ALERT_SENT).stream()
                .map(alert -> new SecurityAlertView(
                        LocalDateTime.ofInstant(alert.occurredAt(), DISPLAY_ZONE),
                        alert.actorId(),
                        events.countByActorAndActionBetween(alert.actorId(), AuditAction.ACCESS_DENIED,
                                alert.occurredAt().minus(ALERT_WINDOW), alert.occurredAt())))
                .toList();
    }

    private void alertIfRepeated(UUID actorId) {
        Instant now = Instant.now();
        Instant since = now.minus(ALERT_WINDOW);
        long attempts = events.countByActorAndActionSince(actorId, AuditAction.ACCESS_DENIED, since);
        if (attempts < ALERT_THRESHOLD
                || events.existsByActorAndActionSince(actorId, AuditAction.SECURITY_ALERT_SENT, since)) {
            return;
        }
        events.append(AuditEvent.securityAlertSent(actorId, now));
        log.warn("SECURITY_ALERT | actorId={} | deniedAttempts={} | windowMinutes={}",
                actorId, attempts, ALERT_WINDOW.toMinutes());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                sendAlertEmail(actorId, attempts);
            }
        });
    }

    /** L'email contiene id dell'utente, numero di tentativi e intervallo, mai le risorse richieste. */
    private void sendAlertEmail(UUID actorId, long attempts) {
        if (alertEmail.isEmpty()) {
            log.warn("SECURITY_ALERT_MAIL_SKIPPED | actorId={} | motivo=picus.security.alert-email non configurato", actorId);
            return;
        }
        MailService mailService = mailServiceProvider.getIfAvailable();
        if (mailService == null) {
            log.warn("SECURITY_ALERT_MAIL_SKIPPED | actorId={} | motivo=nessun MailService disponibile", actorId);
            return;
        }
        try {
            mailService.send(alertEmail, ALERT_MAIL_TEMPLATE, Map.of(
                    "actorId", actorId.toString(),
                    "attempts", attempts,
                    "windowMinutes", ALERT_WINDOW.toMinutes(),
                    "pageUrl", "/banco/sicurezza"));
        } catch (RuntimeException ex) {
            log.warn("SECURITY_ALERT_MAIL_FAILED | actorId={} | errore={}", actorId, ex.getMessage());
        }
    }

    private Object lockFor(UUID actorId) {
        return locks[Math.floorMod(actorId.hashCode(), LOCK_STRIPES)];
    }
}
