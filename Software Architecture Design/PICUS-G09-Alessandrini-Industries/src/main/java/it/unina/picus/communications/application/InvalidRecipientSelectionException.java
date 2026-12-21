package it.unina.picus.communications.application;

/**
 * The chosen selection does not identify any valid recipient.
 */
public class InvalidRecipientSelectionException extends RuntimeException {
    public InvalidRecipientSelectionException(String message) {
        super(message);
    }
}
