package it.unina.picus.catalog.api;

import java.util.UUID;

public record MeasureDto(
        UUID id,
        String name,
        String category,
        String description,
        boolean active
) {}