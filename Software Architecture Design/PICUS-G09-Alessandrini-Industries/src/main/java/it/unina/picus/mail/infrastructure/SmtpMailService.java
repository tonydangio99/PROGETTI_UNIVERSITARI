package it.unina.picus.mail.infrastructure;

import it.unina.picus.mail.api.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.util.Locale;
import java.util.Map;

/**
 * Implementazione di MailService (ADR-023): renderizza il template Thymeleaf e lo invia
 * tramite il server SMTP configurato con spring.mail.*.
 * Senza server SMTP configurato (test, nessun spring.mail.host) l'email non parte e resta
 * solo una riga di log. Il testo dell'email non viene mai registrato nei log, perché contiene
 * la password temporanea o il token di reset in chiaro.
 */
@Service
@Profile("!mail-http")
public class SmtpMailService implements MailService {

    private static final Logger log = LoggerFactory.getLogger(SmtpMailService.class);

    private final TemplateEngine templateEngine;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final MessageSource messageSource;
    private final String from;

    public SmtpMailService(TemplateEngine templateEngine,
                           ObjectProvider<JavaMailSender> mailSenderProvider,
                           MessageSource messageSource,
                           @Value("${picus.mail.from}") String from) {
        this.templateEngine = templateEngine;
        this.mailSenderProvider = mailSenderProvider;
        this.messageSource = messageSource;
        this.from = from;
    }

    @Override
    public void send(String to, String templateName, Map<String, Object> model) {
        Context ctx = new Context(Locale.ITALIAN);
        if (model != null) {
            model.forEach(ctx::setVariable);
        }
        // The .txt extension stops Thymeleaf from adding the default .html suffix and selects the TEXT mode.
        String text = templateEngine.process("mail/" + templateName + ".txt", ctx);

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.info("MAIL_NOT_SENT (no SMTP server configured) | to={} | template={}", to, templateName);
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(messageSource.getMessage("mail.subject." + templateName, null, Locale.ITALIAN));
        message.setText(text);
        mailSender.send(message);
        log.info("MAIL_DISPATCHED | to={} | template={}", to, templateName);
    }
}
