package it.unina.picus.requests.domain;

/**
 * Stato interno di un incarico proposto dal Banco ad un erogatore (ADR-017).
 */
public enum AssignmentStatus {
    PROPOSTO("In attesa di risposta"),
    ACCETTATO("Accettato"),
    RIFIUTATO("Rifiutato"),
    RITIRATO("Ritirato"),
    /** US#90, ADR-032: l'erogatore ha rinunciato a un incarico già accettato, prima dell'appuntamento. */
    RINUNCIATO("Rinunciato"),
    /** US#92, ADR-032: dopo l'appuntamento l'erogatore registra che la misura è stata erogata. */
    EROGATA("Erogata"),
    /** US#92, ADR-032: dopo l'appuntamento l'erogatore registra che la misura non è stata erogata (con motivazione). */
    NON_EROGATA("Non erogata"),
    /** ADR-035: l'erogatore non ha risposto alla proposta entro il timeout configurato. */
    SCADUTO("Scaduto");

    private final String label;

    AssignmentStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
