package it.unina.picus.identity.application;

import it.unina.picus.identity.api.AccountCreatedEvent;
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
 * Invia l'email di benvenuto solo dopo il commit della transazione di creazione account (ADR-023).
 */
@Component
public class AccountCreatedMailListener {

    private static final Logger log = LoggerFactory.getLogger(AccountCreatedMailListener.class);

    private final ObjectProvider<MailService> mailServiceProvider;

    public AccountCreatedMailListener(ObjectProvider<MailService> mailServiceProvider) {
        this.mailServiceProvider = mailServiceProvider;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async
    public void onAccountCreated(AccountCreatedEvent event) {
        MailService mailService = mailServiceProvider.getIfAvailable();
        if (mailService == null) {
            log.warn("Nessun bean MailService disponibile per inviare le credenziali a email={}", event.email());
            return;
        }
        try {
            mailService.send(
                    event.email(),
                    "welcome-account",
                    Map.of(
                            "email", event.email(),
                            "roleLabel", event.role().getLabel(),
                            "temporaryPassword", event.temporaryPassword(),
                            "loginUrl", "/login"
                    )
            );
        } catch (Exception ex) {
            log.warn("Invio email credenziali fallito per accountId={} email={}: {}",
                    event.accountId(), event.email(), ex.getMessage());
        }
    }
}
