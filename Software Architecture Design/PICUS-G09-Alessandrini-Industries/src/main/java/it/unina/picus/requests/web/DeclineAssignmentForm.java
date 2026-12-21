package it.unina.picus.requests.web;

import it.unina.picus.requests.domain.Assignment;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Form per il rifiuto motivato di un incarico proposto da parte dell'erogatore (US#68).
 * La motivazione viene conservata e mostrata al Banco nello storico della richiesta;
 * non vanno inseriti dati personali dell'assistito (ADR-016).
 */
public class DeclineAssignmentForm {

    @NotBlank(message = "La motivazione del rifiuto è obbligatoria")
    @Size(max = Assignment.MAX_REASON_LENGTH, message = "La motivazione non può superare i 255 caratteri")
    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
