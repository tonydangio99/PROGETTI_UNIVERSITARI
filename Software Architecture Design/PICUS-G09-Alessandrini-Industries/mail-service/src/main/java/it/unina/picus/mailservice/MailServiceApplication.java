package it.unina.picus.mailservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Standalone mail microservice extracted from the PICUS monolith: it owns the SMTP
 * configuration and the mail templates, and exposes one internal endpoint.
 */
@SpringBootApplication
public class MailServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(MailServiceApplication.class, args);
    }
}
