package it.unina.picus.communications.domain;

/**
 * Recipient selection modes of US#22 (ADR-011).
 */
public enum SelectionMode {
    ALL_USERS,
    BY_MEASURE,
    SINGLE_USER,
    /** Explicit list of recipients picked one by one (Banco multi-select picker). */
    SELECTED_USERS
}
