package it.unina.picus.communications.application;

import it.unina.picus.communications.domain.SelectionMode;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
class AllUsersSelector implements RecipientSelector {

    private final RecipientQueryService recipients;

    AllUsersSelector(RecipientQueryService recipients) {
        this.recipients = recipients;
    }

    @Override
    public SelectionMode mode() {
        return SelectionMode.ALL_USERS;
    }

    @Override
    public List<RecipientDto> resolve(UUID targetId) {
        return recipients.findAllActive();
    }
}
