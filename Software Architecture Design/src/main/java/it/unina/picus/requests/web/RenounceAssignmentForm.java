package it.unina.picus.requests.web;

import it.unina.picus.requests.domain.Assignment;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Form per la rinuncia motivata a un incarico accettato da parte dell'erogatore (US#90, ADR-032).
 * Nella motivazione non vanno inseriti dati personali dell'assistito (ADR-016).
 */
public class RenounceAssignmentForm {

    @NotBlank(message = "La motivazione della rinuncia è obbligatoria")
    @Size(max = Assignment.MAX_REASON_LENGTH, message = "La motivazione non può superare i 255 caratteri")
    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
