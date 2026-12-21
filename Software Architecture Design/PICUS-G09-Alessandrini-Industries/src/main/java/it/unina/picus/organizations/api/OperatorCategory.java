package it.unina.picus.organizations.api;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Triplice distinzione degli Operatori (ADR-022):
 * - INTERNO_BANCO e ESTERNO_BANCO sono pagati dal Banco e richiedono IBAN;
 * - ESTERNO_OPT è pagato dall'OPT stessa, non rendiconta al Banco e non richiede IBAN.
 */
public enum OperatorCategory {
    INTERNO_BANCO("Operatore interno al Banco", true),
    ESTERNO_BANCO("Operatore esterno al Banco", true),
    ESTERNO_OPT("Operatore esterno appartenente a una OPT", false);

    private final String label;
    private final boolean ibanRequired;

    OperatorCategory(String label, boolean ibanRequired) {
        this.label = label;
        this.ibanRequired = ibanRequired;
    }

    public String getLabel() {
        return label;
    }

    /** Vecchio qualificatore nel nome visualizzato ("… (Operatore Interno)"), come in RecipientNameAdvice. */
    private static final Pattern LEGACY_OPERATOR_QUALIFIER =
            Pattern.compile("^(.*?)\\s*\\((Operatore\\s+(?:Interno|Esterno))\\)\\s*$", Pattern.CASE_INSENSITIVE);

    /**
     * Etichetta completa del ruolo di un erogatore, come il ruolo attivo mostrato negli account
     * (RecipientNameAdvice): per un Operatore la categoria specifica, con ripiego sul vecchio
     * qualificatore nel nome ("Operatore Interno"/"Operatore Esterno") e infine sul generico
     * "Operatore"; per una OPT semplicemente "OPT".
     */
    public static String labelFor(RecipientType type, OperatorCategory category, String displayName) {
        if (type == RecipientType.OPT) {
            return "OPT";
        }
        if (category != null) {
            return category.getLabel();
        }
        String legacy = legacyLabel(displayName);
        return legacy != null ? legacy : "Operatore";
    }

    private static String legacyLabel(String displayName) {
        if (displayName == null) {
            return null;
        }
        Matcher matcher = LEGACY_OPERATOR_QUALIFIER.matcher(displayName);
        if (!matcher.matches()) {
            return null;
        }
        return matcher.group(2).trim().toLowerCase().contains("interno")
                ? "Operatore Interno" : "Operatore Esterno";
    }

    public boolean requiresIban() {
        return ibanRequired;
    }
}
