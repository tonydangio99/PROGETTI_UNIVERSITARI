package it.unina.picus.identity.api;

/**
 * Servizio pubblico del modulo identity per il cambio password dell'utente autenticato (ADR-023, US #87).
 */
public interface PasswordChangeService {

    /**
     * Cambia la password dell'utente autenticato corrente, azzera {@code mustChangePassword}
     * e revoca le altre sessioni attive dell'utente mantenendo valida la sessione corrente.
     *
     * @param currentPassword  password attuale in chiaro
     * @param newPassword      nuova password in chiaro
     * @param confirmPassword  conferma della nuova password
     * @param currentSessionId id della sessione HTTP corrente da non revocare (può essere {@code null})
     * @throws PasswordChangeValidationException se una o più regole di validazione sono violate
     */
    void changeOwnPassword(String currentPassword,
                           String newPassword,
                           String confirmPassword,
                           String currentSessionId);
}
