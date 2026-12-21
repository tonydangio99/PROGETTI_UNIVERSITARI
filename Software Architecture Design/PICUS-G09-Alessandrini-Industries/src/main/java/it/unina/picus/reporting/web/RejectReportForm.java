package it.unina.picus.reporting.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Form for rejecting a quarterly report with a mandatory reason (US#98, ADR-028).
 */
public class RejectReportForm {

    @NotBlank(message = "Inserisci la motivazione del rifiuto")
    @Size(max = 2000, message = "La motivazione non può superare i 2000 caratteri")
    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}