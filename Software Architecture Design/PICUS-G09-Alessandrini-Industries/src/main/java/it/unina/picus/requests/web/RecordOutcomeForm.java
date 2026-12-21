package it.unina.picus.requests.web;

import it.unina.picus.requests.domain.Assignment;
import it.unina.picus.requests.domain.AssignmentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Form con cui l'erogatore registra l'esito dell'incarico a fine appuntamento (US#92, ADR-032):
 * "Erogata" o "Non erogata" (motivazione obbligatoria) e, facoltativa, una misura suggerita.
 * Nella motivazione non vanno inseriti dati personali dell'assistito (ADR-016).
 */
public class RecordOutcomeForm {

    @NotNull(message = "Indica se la misura è stata erogata oppure no")
    private AssignmentStatus outcome;

    @Size(max = Assignment.MAX_REASON_LENGTH, message = "La motivazione non può superare i 255 caratteri")
    private String reason;

    private UUID suggestedMeasureId;

    public AssignmentStatus getOutcome() {
        return outcome;
    }

    public void setOutcome(AssignmentStatus outcome) {
        this.outcome = outcome;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public UUID getSuggestedMeasureId() {
        return suggestedMeasureId;
    }

    public void setSuggestedMeasureId(UUID suggestedMeasureId) {
        this.suggestedMeasureId = suggestedMeasureId;
    }
}
