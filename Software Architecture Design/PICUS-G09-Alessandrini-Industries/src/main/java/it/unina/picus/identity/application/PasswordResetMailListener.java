package it.unina.picus.identity.application;

import it.unina.picus.identity.api.PasswordResetRequestedEvent;
import it.unina.picus.mail.api.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;

/**
 * Invia l'email di recupero password solo dopo il commit della transazione (ADR-023).
 */
@Component
public class PasswordResetMailListener {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailListener.class);

    private final ObjectProvider<MailService> mailServiceProvider;

    public PasswordResetMailListener(ObjectProvider<MailService> mailServiceProvider) {
        this.mailServiceProvider = mailServiceProvider;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async
    public void onPasswordResetRequested(PasswordResetRequestedEvent event) {
        MailService mailService = mailServiceProvider.getIfAvailable();
        if (mailService == null) {
            log.warn("Nessun bean MailService disponibile per inviare il reset password a email={}", event.email());
            return;
        }
        try {
            mailService.send(
                    event.email(),
                    "password-reset",
                    Map.of(
                            "email", event.email(),
                            "resetUrl", "/reset-password?token=" + event.rawToken()
                    )
            );
        } catch (Exception ex) {
            log.warn("Invio email recupero password fallito per userId={} email={}: {}",
                    event.userId(), event.email(), ex.getMessage());
        }
    }
}
