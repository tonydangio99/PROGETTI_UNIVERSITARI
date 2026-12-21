package it.unina.picus.mailservice;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.util.Map;

/** Internal contract between the PICUS monolith and the mail microservice. */
public record SendMailRequest(
        @Email(message = "Destinatario non valido") @NotBlank String to,
        @NotBlank String template,
        Map<String, Object> variables
) {}
