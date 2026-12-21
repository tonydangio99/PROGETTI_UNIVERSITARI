package it.unina.picus.requests.domain;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Value object con i dati dell'appuntamento inseriti dall'erogatore all'accettazione (ADR-017).
 */
public record AppointmentDetails(
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        AppointmentModality modality,
        String location,
        String contactPerson,
        String videoCallLink
) {

    public AppointmentDetails {
        Objects.requireNonNull(date, "La data dell'appuntamento è obbligatoria");
        Objects.requireNonNull(startTime, "L'ora di inizio è obbligatoria");
        Objects.requireNonNull(endTime, "L'ora di fine è obbligatoria");
        Objects.requireNonNull(modality, "La modalità dell'appuntamento è obbligatoria");

        if (!endTime.isAfter(startTime)) {
            throw new IllegalArgumentException("L'ora di fine deve essere successiva all'ora di inizio");
        }

        if (modality == AppointmentModality.PRESENZA) {
            if (location == null || location.isBlank()) {
                throw new IllegalArgumentException("Il luogo è obbligatorio per gli appuntamenti in presenza");
            }
            if (contactPerson == null || contactPerson.isBlank()) {
                throw new IllegalArgumentException("Il referente è obbligatorio per gli appuntamenti in presenza");
            }
            location = location.trim();
            contactPerson = contactPerson.trim();
            videoCallLink = null;
        } else {
            if (videoCallLink == null || videoCallLink.isBlank()) {
                throw new IllegalArgumentException("Il collegamento alla videochiamata è obbligatorio per gli appuntamenti a distanza");
            }
            location = null;
            contactPerson = null;
            videoCallLink = videoCallLink.trim();
        }
    }

    public static AppointmentDetails inPerson(LocalDate date, LocalTime startTime, LocalTime endTime,
                                              String location, String contactPerson) {
        return new AppointmentDetails(date, startTime, endTime, AppointmentModality.PRESENZA, location, contactPerson, null);
    }

    public static AppointmentDetails remote(LocalDate date, LocalTime startTime, LocalTime endTime,
                                            String videoCallLink) {
        return new AppointmentDetails(date, startTime, endTime, AppointmentModality.DISTANZA, null, null, videoCallLink);
    }
}
