package it.unina.picus.catalog.domain;

import java.util.Objects;

public class SupportMeasure {
    private final SupportMeasureId id;
    private String name;
    private String category;
    private String description;
    private boolean active;

    public SupportMeasure(SupportMeasureId id, String name, String category, String description, boolean active) {
        this.id = Objects.requireNonNull(id, "L'ID della misura è obbligatorio");
        validateFields(name, category);
        this.name = name.trim();
        this.category = category.trim();
        this.description = description != null ? description.trim() : "";
        this.active = active;
    }

    public void update(String name, String category, String description) {
        validateFields(name, category);
        this.name = name.trim();
        this.category = category.trim();
        this.description = description != null ? description.trim() : "";
    }

    public void deactivate() {
        this.active = false;
    }

    private void validateFields(String name, String category) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Il nome della misura è obbligatorio");
        }
        if (category == null || category.isBlank()) {
            throw new IllegalArgumentException("La categoria della misura è obbligatoria");
        }
    }

    public SupportMeasureId getId() { return id; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public boolean isActive() { return active; }
}