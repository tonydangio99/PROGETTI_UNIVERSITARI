package it.unina.picus.organizations.application;

public class DuplicateTaxCodeException extends RuntimeException {
    public DuplicateTaxCodeException(String message) {
        super(message);
    }
}
