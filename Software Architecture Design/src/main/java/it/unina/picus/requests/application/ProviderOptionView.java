package it.unina.picus.requests.application;

import it.unina.picus.organizations.api.GeoPointDto;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.requests.domain.AssignmentStatus;

import java.util.Locale;
import java.util.UUID;

/**
 * Erogatore (OPT o Operatore) a cui il Banco può proporre una richiesta (US#38, ADR-017).
 * {@code previousOutcome} è {@code RIFIUTATO} o {@code RINUNCIATO} se l'erogatore ha già avuto
 * questa richiesta, così il Banco sa chi scegliere come nuovo erogatore (US#93); altrimenti è {@code null}.
 */
public record ProviderOptionView(
        UUID id,
        String name,
        RecipientType type,
        String city,
        Double distanceKm,
        GeoPointDto location,
        AssignmentStatus previousOutcome,
        OperatorCategory operatorCategory
) {
    public ProviderOptionView(UUID id, String name, RecipientType type, String city,
                              Double distanceKm, GeoPointDto location) {
        this(id, name, type, city, distanceKm, location, null, null);
    }

    /**
     * Etichetta del ruolo: "OPT" per una OPT, altrimenti il ruolo specifico dell'Operatore
     * (interno/esterno al Banco o esterno di una OPT), come negli account.
     */
    public String typeLabel() {
        return OperatorCategory.labelFor(type, operatorCategory, name);
    }

    /** Nota mostrata accanto all'erogatore nell'elenco di assegnazione, o {@code null}. */
    public String previousOutcomeLabel() {
        if (previousOutcome == AssignmentStatus.RIFIUTATO) {
            return "ha rifiutato in precedenza";
        }
        if (previousOutcome == AssignmentStatus.RINUNCIATO) {
            return "ha rinunciato in precedenza";
        }
        if (previousOutcome == AssignmentStatus.SCADUTO) {
            return "ha lasciato scadere la proposta";
        }
        return null;
    }

    public String formattedDistance() {
        if (distanceKm == null) {
            return "Distanza n.d.";
        }
        if (distanceKm < 0.05) {
            return "0 km";
        }
        return String.format(Locale.ITALIAN, "%.1f km", distanceKm);
    }
}
