package it.unina.picus.identity.api;

public enum Role {
    BANCO("Amministratore Banco Alimentare"),
    OPT("Organizzazione Partner Territoriale (OPT)"),
    OPERATORE("Operatore (Interno / Esterno)");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
