package it.unina.picus.requests.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Form per il rifiuto motivato di una richiesta da parte del Banco (US#39).
 */
public class RejectRequestForm {

    @NotBlank(message = "La motivazione del rifiuto è obbligatoria")
    @Size(max = 255, message = "La motivazione non può superare i 255 caratteri")
    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}