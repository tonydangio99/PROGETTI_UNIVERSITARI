package it.unina.picus.reporting.application;

import java.util.UUID;

/**
 * Total beneficiaries of one measure in a quarter, summed over the submitted OPT reports
 * matching the current Banco filters (US#146, ADR-034). A person assisted for more than
 * one measure is counted once per measure: these are totals of measures, not of people.
 */
public record OptMeasureTotalView(UUID measureId, String measureName, int total) {}
