package it.unina.picus.reporting.application;

import java.time.LocalDate;

/** A period for which the Operatore can still start a report (ADR-025). */
public record OpenPeriodView(String code, String label, LocalDate deadline) {}
