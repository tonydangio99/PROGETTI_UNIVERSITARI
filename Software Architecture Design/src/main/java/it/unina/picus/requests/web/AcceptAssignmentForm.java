package it.unina.picus.requests.web;

import it.unina.picus.requests.domain.AppointmentModality;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Form per l'accettazione di un incarico tramite selezione di uno slot disponibile (US#21, ADR-017, ADR-020).
 */
public class AcceptAssignmentForm {

    @NotNull(message = "Selezionare uno slot disponibile")
    private UUID slotId;

    @NotNull(message = "Selezionare la modalità dell'appuntamento")
    private AppointmentModality modality = AppointmentModality.PRESENZA;

    private String location;
    private String contactPerson;
    private String videoCallLink;

    public UUID getSlotId() { return slotId; }
    public void setSlotId(UUID slotId) { this.slotId = slotId; }

    public AppointmentModality getModality() { return modality; }
    public void setModality(AppointmentModality modality) { this.modality = modality; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public String getContactPerson() { return contactPerson; }
    public void setContactPerson(String contactPerson) { this.contactPerson = contactPerson; }

    public String getVideoCallLink() { return videoCallLink; }
    public void setVideoCallLink(String videoCallLink) { this.videoCallLink = videoCallLink; }
}
