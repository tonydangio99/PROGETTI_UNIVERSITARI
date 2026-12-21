package it.unina.picus.reporting.application;

import java.util.UUID;

/** Opzione operatore selezionabile per il filtraggio e l'esportazione della rendicontazione (US#40). */
public record ExportOperatorOptionView(UUID id, String label) {
}
