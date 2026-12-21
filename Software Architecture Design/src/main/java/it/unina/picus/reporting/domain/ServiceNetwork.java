package it.unina.picus.reporting.domain;

/** Section 5, "Rete dei servizi" (ADR-025). Every field may be null while the report is a draft. */
public record ServiceNetwork(Integer householdsToPublicServices, Integer householdsToPrivateServices) {

    public static final ServiceNetwork EMPTY = new ServiceNetwork(null, null);
}
