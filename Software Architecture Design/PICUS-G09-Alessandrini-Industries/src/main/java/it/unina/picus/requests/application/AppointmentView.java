package it.unina.picus.requests.application;

import it.unina.picus.requests.domain.AppointmentDetails;
import it.unina.picus.requests.domain.AppointmentModality;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Dati dell'appuntamento esposti nelle viste applicative (ADR-017).
 */
public record AppointmentView(
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        AppointmentModality modality,
        String location,
        String contactPerson,
        String videoCallLink
) {
    public static AppointmentView from(AppointmentDetails details) {
        if (details == null) {
            return null;
        }
        return new AppointmentView(
                details.date(),
                details.startTime(),
                details.endTime(),
                details.modality(),
                details.location(),
                details.contactPerson(),
                details.videoCallLink()
        );
    }
}
