package it.unina.picus.mail.api;

import java.util.Map;

/**
 * Contratto pubblico del modulo mail (ADR-023).
 * Nasconde il server SMTP ai moduli applicativi.
 */
public interface MailService {
    void send(String to, String templateName, Map<String, Object> model);
}
