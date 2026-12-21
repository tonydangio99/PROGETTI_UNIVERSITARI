package it.unina.picus.mail.infrastructure;

import it.unina.picus.mail.api.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.Map;

/**
 * MailService backed by the standalone mail microservice (profile "mail-http"):
 * posts the internal send request to mail-service and retries transient failures.
 * The in-process SMTP implementation stays available under any other profile.
 */
@Service
@Profile("mail-http")
public class HttpMailService implements MailService {

    private static final Logger log = LoggerFactory.getLogger(HttpMailService.class);
    private static final int MAX_ATTEMPTS = 3;

    private final RestClient restClient;
    private final String internalToken;

    @Autowired
    public HttpMailService(@Value("${picus.mail.service-url:http://localhost:8081}") String serviceUrl,
                           @Value("${picus.mail.internal-token:}") String internalToken) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder()
                .baseUrl(serviceUrl)
                .requestFactory(factory)
                .build();
        this.internalToken = internalToken;
    }

    /** For tests: injects a pre-built RestClient (e.g. bound to MockRestServiceServer). */
    HttpMailService(RestClient restClient, String internalToken) {
        this.restClient = restClient;
        this.internalToken = internalToken;
    }

    @Override
    public void send(String to, String templateName, Map<String, Object> model) {
        Map<String, Object> body = Map.of(
                "to", to,
                "template", templateName,
                "variables", model == null ? Map.of() : model);
        RestClientException lastFailure = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                RestClient.RequestBodySpec spec = restClient.post()
                        .uri("/internal/mail/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body);
                if (internalToken != null && !internalToken.isBlank()) {
                    spec = spec.header("X-Internal-Token", internalToken);
                }
                spec.retrieve().toBodilessEntity();
                log.info("MAIL_DISPATCHED (via mail-service) | to={} | template={}", to, templateName);
                return;
            } catch (RestClientException ex) {
                lastFailure = ex;
                // 4xx (validation/auth/template) will not heal by retrying.
                if (ex.getMessage() != null && ex.getMessage().startsWith("4")) {
                    break;
                }
                if (attempt < MAX_ATTEMPTS) {
                    try {
                        Thread.sleep(200L * attempt);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        throw new IllegalStateException("Invio email tramite mail-service fallito per template=" + templateName,
                lastFailure);
    }
}
