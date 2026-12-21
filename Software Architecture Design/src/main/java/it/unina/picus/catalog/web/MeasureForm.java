package it.unina.picus.catalog.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class MeasureForm {

    @NotBlank(message = "Il nome della misura è obbligatorio")
    @Size(max = 255, message = "Il nome non può superare i 255 caratteri")
    private String name;

    @NotBlank(message = "La categoria è obbligatoria")
    @Size(max = 255, message = "La categoria non può superare i 255 caratteri")
    private String category;

    @Size(max = 500, message = "La descrizione non può superare i 500 caratteri")
    private String description;

    public MeasureForm() {}

    public MeasureForm(String name, String category, String description) {
        this.name = name;
        this.category = category;
        this.description = description;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}