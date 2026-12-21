package it.unina.picus.catalog.domain;

import java.util.Objects;
import java.util.UUID;

public record SupportMeasureId(UUID value) {

    public SupportMeasureId {
        Objects.requireNonNull(value, "L'identificativo della misura non può essere nullo");
    }

    public static SupportMeasureId newId() {
        return new SupportMeasureId(UUID.randomUUID());
    }
}