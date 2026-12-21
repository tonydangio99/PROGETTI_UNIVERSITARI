package it.unina.picus.identity.api;

import java.util.List;

/**
 * Eccezione sollevata quando la richiesta di cambio password viola una o più regole di validazione (ADR-023, US #87).
 */
public class PasswordChangeValidationException extends RuntimeException {

    public record FieldError(String field, String message) {
    }

    private final List<FieldError> fieldErrors;

    public PasswordChangeValidationException(List<FieldError> fieldErrors) {
        super(fieldErrors.stream().map(FieldError::message).reduce((a, b) -> a + " " + b).orElse(""));
        this.fieldErrors = List.copyOf(fieldErrors);
    }

    public List<FieldError> getFieldErrors() {
        return fieldErrors;
    }
}
