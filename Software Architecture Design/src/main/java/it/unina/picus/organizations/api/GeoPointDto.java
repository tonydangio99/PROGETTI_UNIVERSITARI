package it.unina.picus.organizations.api;

/**
 * Coordinate WGS84 del centroide del comune di un OPT o Operatore (ADR-019).
 * Servono al client per chiedere a OSRM il percorso stradale tra due comuni.
 */
public record GeoPointDto(double latitude, double longitude) {}
