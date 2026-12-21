package it.unina.picus.organizations.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * One interval during which a recipient declared a measure as offered (ADR-034): opened when
 * the measure is added to the offered set, closed when it is removed. The quarterly OPT report
 * includes every measure offered at any moment of the quarter, even one removed before the
 * draft was ever opened.
 */
@Entity
@Table(name = "offered_measure_history")
class OfferedMeasureHistoryEntity {

    @Id
    private UUID id;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    @Column(name = "measure_id", nullable = false)
    private UUID measureId;

    @Column(name = "valid_from", nullable = false)
    private Instant validFrom;

    @Column(name = "valid_to")
    private Instant validTo;

    protected OfferedMeasureHistoryEntity() {
    }

    OfferedMeasureHistoryEntity(UUID id, UUID recipientId, UUID measureId, Instant validFrom, Instant validTo) {
        this.id = id;
        this.recipientId = recipientId;
        this.measureId = measureId;
        this.validFrom = validFrom;
        this.validTo = validTo;
    }

    UUID getId() { return id; }
    UUID getRecipientId() { return recipientId; }
    UUID getMeasureId() { return measureId; }
    Instant getValidFrom() { return validFrom; }
    Instant getValidTo() { return validTo; }
    void setValidTo(Instant validTo) { this.validTo = validTo; }
}
