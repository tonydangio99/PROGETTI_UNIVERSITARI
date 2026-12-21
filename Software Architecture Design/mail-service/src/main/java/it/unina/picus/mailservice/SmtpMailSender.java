package it.unina.picus.mailservice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * SMTP sender moved verbatim from the monolith (ADR-023): renders the Thymeleaf
 * template and sends through the configured SMTP server. The message text is never
 * logged because it can contain temporary passwords or reset tokens.
 */
@Service
public class SmtpMailSender {

    private static final Logger log = LoggerFactory.getLogger(SmtpMailSender.class);

    static final Set<String> ALLOWED_TEMPLATES = Set.of(
            "welcome-account", "password-reset", "security-alert");

    private final TemplateEngine templateEngine;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final MessageSource messageSource;
    private final String from;

    public SmtpMailSender(TemplateEngine templateEngine,
                          ObjectProvider<JavaMailSender> mailSenderProvider,
                          MessageSource messageSource,
                          @Value("${picus.mail.from}") String from) {
        this.templateEngine = templateEngine;
        this.mailSenderProvider = mailSenderProvider;
        this.messageSource = messageSource;
        this.from = from;
    }

    public boolean isAllowedTemplate(String templateName) {
        return ALLOWED_TEMPLATES.contains(templateName);
    }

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
