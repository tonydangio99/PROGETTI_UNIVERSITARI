package it.unina.picus.communications.web;

import it.unina.picus.communications.domain.SelectionMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public class NewCommunicationForm {

    @NotBlank(message = "L'oggetto è obbligatorio")
    @Size(max = 255, message = "L'oggetto può contenere al massimo 255 caratteri")
    private String subject;

    @NotBlank(message = "Il testo è obbligatorio")
    @Size(max = 5000, message = "Il testo può contenere al massimo 5000 caratteri")
    private String body;

    @NotNull(message = "Selezionare i destinatari")
    private SelectionMode mode;

    private UUID measureId;
    private UUID recipientId;
    /** Recipients picked one by one in SELECTED_USERS mode (the picker chips). */
    private List<UUID> recipientIds;

    /** Target id that matters for the chosen mode. */
    UUID targetId() {
        if (mode == null) {
            return null;
        }
        return switch (mode) {
            case ALL_USERS, SELECTED_USERS -> null;
            case BY_MEASURE -> measureId;
            case SINGLE_USER -> recipientId;
        };
    }

    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public SelectionMode getMode() { return mode; }
    public void setMode(SelectionMode mode) { this.mode = mode; }
    public UUID getMeasureId() { return measureId; }
    public void setMeasureId(UUID measureId) { this.measureId = measureId; }
    public UUID getRecipientId() { return recipientId; }
    public void setRecipientId(UUID recipientId) { this.recipientId = recipientId; }
    public List<UUID> getRecipientIds() { return recipientIds; }
    public void setRecipientIds(List<UUID> recipientIds) { this.recipientIds = recipientIds; }
}
