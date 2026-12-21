package it.unina.picus.mail;

import it.unina.picus.mail.api.MailService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

/**
 * Renders the mail templates with the Thymeleaf engine configured by Spring Boot and hands
 * the email to the SMTP sender (ADR-023). The sender is a mock: no SMTP server is needed.
 */
@SpringBootTest
class MailServiceIntegrationTest {

    @Autowired
    private MailService mailService;

    @MockitoBean
    private JavaMailSender mailSender;

    @Test
    void sendsThePasswordResetEmail() {
        mailService.send("utente@picus.it", "password-reset", Map.of(
                "email", "utente@picus.it",
                "resetUrl", "/reset-password?token=abc"));

        SimpleMailMessage message = sentMessage();
        assertThat(message.getTo()).containsExactly("utente@picus.it");
        assertThat(message.getFrom()).isEqualTo("noreply@picus.local");
        assertThat(message.getSubject()).isEqualTo("PICUS: ripristino della password");
        assertThat(message.getText()).contains("/reset-password?token=abc");
    }

    @Test
    void sendsTheWelcomeEmail() {
        mailService.send("utente@picus.it", "welcome-account", Map.of(
                "email", "utente@picus.it",
                "roleLabel", "OPT",
                "temporaryPassword", "Temporanea!2026",
                "loginUrl", "/login"));

        SimpleMailMessage message = sentMessage();
        assertThat(message.getTo()).containsExactly("utente@picus.it");
        assertThat(message.getSubject()).isEqualTo("PICUS: le tue credenziali di accesso");
        assertThat(message.getText()).contains("Temporanea!2026", "OPT");
    }

    private SimpleMailMessage sentMessage() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        return captor.getValue();
    }
}
