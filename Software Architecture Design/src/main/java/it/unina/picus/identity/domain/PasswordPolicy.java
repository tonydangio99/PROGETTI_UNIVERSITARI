package it.unina.picus.identity.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Policy condivisa per la validazione delle password (ADR-023, US #87 e US #121).
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;

    public record FieldError(String field, String message) {
    }

    private PasswordPolicy() {
    }

    public static List<String> validateNewPassword(String newPassword, String confirmPassword) {
        return validateNewPasswordByField(newPassword, confirmPassword).stream()
                .map(FieldError::message)
                .toList();
    }

    public static List<FieldError> validateNewPasswordByField(String newPassword, String confirmPassword) {
        List<FieldError> errors = new ArrayList<>();
        if (newPassword == null || newPassword.length() < MIN_LENGTH) {
            errors.add(new FieldError("newPassword",
                    "La nuova password deve contenere almeno " + MIN_LENGTH + " caratteri."));
        } else {
            boolean hasDigit = false;
            boolean hasSpecial = false;
            for (int i = 0; i < newPassword.length(); i++) {
                char c = newPassword.charAt(i);
                if (Character.isDigit(c)) {
                    hasDigit = true;
                } else if (!Character.isLetterOrDigit(c) && !Character.isWhitespace(c)) {
                    hasSpecial = true;
                }
            }
            if (!hasDigit) {
                errors.add(new FieldError("newPassword",
                        "La nuova password deve contenere almeno un numero."));
            }
            if (!hasSpecial) {
                errors.add(new FieldError("newPassword",
                        "La nuova password deve contenere almeno un carattere speciale."));
            }
        }

        if (confirmPassword == null || !confirmPassword.equals(newPassword)) {
            errors.add(new FieldError("confirmPassword",
                    "La conferma della password non coincide."));
        }
        return List.copyOf(errors);
    }
}
