package it.unina.picus.mailservice;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Internal endpoint called only by the PICUS monolith (HttpMailService).
 * If a shared token is configured (picus.mail.internal-token), every request must
 * carry it in X-Internal-Token, so the service cannot be used as an open relay.
 */
@RestController
public class MailController {

    private final SmtpMailSender mailSender;
    private final String internalToken;

    public MailController(SmtpMailSender mailSender,
                          @Value("${picus.mail.internal-token:}") String internalToken) {
        this.mailSender = mailSender;
        this.internalToken = internalToken;
    }

    @PostMapping("/internal/mail/send")
    public void send(@RequestHeader(value = "X-Internal-Token", required = false) String token,
                     @Valid @RequestBody SendMailRequest request) {
        if (internalToken != null && !internalToken.isBlank() && !internalToken.equals(token)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token interno non valido");
        }
        if (!mailSender.isAllowedTemplate(request.template())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Template non consentito: " + request.template());
        }
        mailSender.send(request.to(), request.template(), request.variables());
    }
}
