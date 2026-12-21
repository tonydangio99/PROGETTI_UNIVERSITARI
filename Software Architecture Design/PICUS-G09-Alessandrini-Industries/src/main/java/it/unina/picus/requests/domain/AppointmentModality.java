package it.unina.picus.requests.domain;

/**
 * Modalità di svolgimento dell'appuntamento fissato dall'erogatore (ADR-017).
 */
public enum AppointmentModality {
    PRESENZA("In presenza"),
    DISTANZA("A distanza");

    private final String label;

    AppointmentModality(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
