package it.unina.picus.requests.domain;

/**
 * Stato pubblico della richiesta di servizio visibile alla OPT richiedente (ADR-017).
 */
public enum RequestStatus {
    IN_ATTESA("In attesa"),
    PROGRAMMATA("Accettata"),
    RIFIUTATA("Rifiutata"),
    ANNULLATA("Annullata"),
    COMPLETATA("Completata");

    private final String label;

    RequestStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
