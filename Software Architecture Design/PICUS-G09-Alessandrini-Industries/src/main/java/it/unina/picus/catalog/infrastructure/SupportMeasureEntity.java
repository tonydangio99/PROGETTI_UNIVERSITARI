package it.unina.picus.catalog.infrastructure;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "support_measures")
public class SupportMeasureEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String category;

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private boolean active;

    protected SupportMeasureEntity() {}

    public SupportMeasureEntity(UUID id, String name, String category, String description, boolean active) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.description = description;
        this.active = active;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public boolean isActive() { return active; }
}