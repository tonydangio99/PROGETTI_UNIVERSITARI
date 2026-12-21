package it.unina.picus.communications.application;

import it.unina.picus.communications.domain.SelectionMode;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
class SingleUserSelector implements RecipientSelector {

    private final RecipientQueryService recipients;

    SingleUserSelector(RecipientQueryService recipients) {
        this.recipients = recipients;
    }

    @Override
    public SelectionMode mode() {
        return SelectionMode.SINGLE_USER;
    }

    @Override
    public List<RecipientDto> resolve(UUID recipientId) {
        if (recipientId == null) {
            throw new InvalidRecipientSelectionException("Selezionare un destinatario");
        }
        return recipients.findByUserId(recipientId)
                .map(List::of)
                .orElseThrow(() -> new InvalidRecipientSelectionException("Destinatario non valido"));
    }
}
