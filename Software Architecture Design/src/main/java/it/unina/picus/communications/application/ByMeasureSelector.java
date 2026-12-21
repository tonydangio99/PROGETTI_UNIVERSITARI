package it.unina.picus.communications.application;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.communications.domain.SelectionMode;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
class ByMeasureSelector implements RecipientSelector {

    private final RecipientQueryService recipients;
    private final CatalogQueryService catalog;

    ByMeasureSelector(RecipientQueryService recipients, CatalogQueryService catalog) {
        this.recipients = recipients;
        this.catalog = catalog;
    }

    @Override
    public SelectionMode mode() {
        return SelectionMode.BY_MEASURE;
    }

    @Override
    public List<RecipientDto> resolve(UUID measureId) {
        if (measureId == null) {
            throw new InvalidRecipientSelectionException("Selezionare una misura");
        }
        catalog.findById(measureId)
                .filter(MeasureDto::active)
                .orElseThrow(() -> new InvalidRecipientSelectionException("La misura selezionata non è attiva"));
        return recipients.findActiveByMeasure(measureId);
    }
}
