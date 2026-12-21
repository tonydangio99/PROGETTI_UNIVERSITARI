package it.unina.picus.communications.application;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.communications.domain.Communication;
import it.unina.picus.communications.domain.CommunicationRepository;
import it.unina.picus.communications.domain.ReadReceipt;
import it.unina.picus.communications.domain.ReadReceiptRepository;
import it.unina.picus.communications.domain.ReceiptStatus;
import it.unina.picus.communications.domain.SelectionMode;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CommunicationServiceTest {

    private final RecipientDto caritas = new RecipientDto(UUID.randomUUID(), "OPT Caritas Aversa", RecipientType.OPT);
    private final RecipientDto rossi = new RecipientDto(UUID.randomUUID(), "Dr. Rossi", RecipientType.OPERATORE);

    private final CommunicationRepository communications = mock(CommunicationRepository.class);
    private final ReadReceiptRepository receipts = mock(ReadReceiptRepository.class);

    /** Fake strategy: returns a fixed list and remembers the target it received. */
    private static final class FakeSelector implements RecipientSelector {
        final SelectionMode mode;
        final List<RecipientDto> result;
        UUID receivedTarget;

        FakeSelector(SelectionMode mode, List<RecipientDto> result) {
            this.mode = mode;
            this.result = result;
        }

        @Override public SelectionMode mode() { return mode; }
        @Override public List<RecipientDto> resolve(UUID targetId) {
            receivedTarget = targetId;
            return result;
        }
    }

    private CommunicationService serviceWith(RecipientSelector... selectors) {
        return new CommunicationService(List.of(selectors), communications, receipts,
                mock(CatalogQueryService.class), mock(RecipientQueryService.class), mock(CurrentUserProvider.class));
    }

    @SuppressWarnings("unchecked")
    private List<ReadReceipt> savedReceipts() {
        ArgumentCaptor<List<ReadReceipt>> captor = ArgumentCaptor.forClass(List.class);
        verify(receipts).saveAll(captor.capture());
        return captor.getValue();
    }

    @Test
    void sendByMeasureCreatesOneUnreadReceiptPerOptAndOperatore() {
        UUID measureId = UUID.randomUUID();
        FakeSelector byMeasure = new FakeSelector(SelectionMode.BY_MEASURE, List.of(caritas, rossi));
        CommunicationService service = serviceWith(byMeasure, new FakeSelector(SelectionMode.ALL_USERS, List.of()));

        UUID communicationId = service.send(
                "Aggiornamento Linee Guida", "Testo dell'avviso", SelectionMode.BY_MEASURE, measureId);

        assertThat(byMeasure.receivedTarget).isEqualTo(measureId);

        ArgumentCaptor<Communication> saved = ArgumentCaptor.forClass(Communication.class);
        verify(communications).save(saved.capture());
        assertThat(saved.getValue().getId()).isEqualTo(communicationId);
        assertThat(saved.getValue().getSelectionTargetId()).isEqualTo(measureId);

        assertThat(savedReceipts())
                .allSatisfy(r -> {
                    assertThat(r.getStatus()).isEqualTo(ReceiptStatus.NON_LETTO);
                    assertThat(r.getReadAt()).isNull();
                    assertThat(r.getCommunicationId()).isEqualTo(communicationId);
                })
                .extracting(ReadReceipt::getRecipientId)
                .containsExactly(caritas.id(), rossi.id());
    }

    @Test
    void duplicateRecipientsGetASingleReceipt() {
        CommunicationService service = serviceWith(
                new FakeSelector(SelectionMode.ALL_USERS, List.of(caritas, caritas, rossi)));

        service.send("Oggetto", "Testo", SelectionMode.ALL_USERS, null);

        assertThat(savedReceipts()).hasSize(2);
    }

    @Test
    void sendToSelectedUsersCreatesOneReceiptPerDistinctRecipient() {
        RecipientQueryService recipients = mock(RecipientQueryService.class);
        when(recipients.findByUserId(caritas.id())).thenReturn(Optional.of(caritas));
        when(recipients.findByUserId(rossi.id())).thenReturn(Optional.of(rossi));
        CommunicationService service = new CommunicationService(
                List.of(), communications, receipts,
                mock(CatalogQueryService.class), recipients, mock(CurrentUserProvider.class));

        service.sendToSelectedUsers("Oggetto", "Testo", List.of(caritas.id(), rossi.id(), caritas.id()));

        assertThat(savedReceipts()).hasSize(2);
        ArgumentCaptor<Communication> captor = ArgumentCaptor.forClass(Communication.class);
        verify(communications).save(captor.capture());
        assertThat(captor.getValue().getSelectionMode()).isEqualTo(SelectionMode.SELECTED_USERS);
    }

    @Test
    void sendToSelectedUsersRejectsUnknownOrMissingRecipientsWithoutSaving() {
        RecipientQueryService recipients = mock(RecipientQueryService.class);
        when(recipients.findByUserId(caritas.id())).thenReturn(Optional.of(caritas));
        CommunicationService service = new CommunicationService(
                List.of(), communications, receipts,
                mock(CatalogQueryService.class), recipients, mock(CurrentUserProvider.class));

        assertThatThrownBy(() -> service.sendToSelectedUsers(
                "Oggetto", "Testo", List.of(caritas.id(), UUID.randomUUID())))
                .isInstanceOf(InvalidRecipientSelectionException.class);
        assertThatThrownBy(() -> service.sendToSelectedUsers("Oggetto", "Testo", List.of()))
                .isInstanceOf(InvalidRecipientSelectionException.class);
        verify(communications, never()).save(any());
        verify(receipts, never()).saveAll(any());
    }

    @Test
    void allUsersIgnoresAnyTargetId() {
        FakeSelector all = new FakeSelector(SelectionMode.ALL_USERS, List.of(caritas));

        serviceWith(all).send("Oggetto", "Testo", SelectionMode.ALL_USERS, UUID.randomUUID());

        assertThat(all.receivedTarget).isNull();
    }

    @Test
    void rejectsMissingMode() {
        CommunicationService service = serviceWith(new FakeSelector(SelectionMode.ALL_USERS, List.of(caritas)));

        assertThatThrownBy(() -> service.send("Oggetto", "Testo", null, null))
                .isInstanceOf(InvalidRecipientSelectionException.class);
        verify(communications, never()).save(any());
    }

    @Test
    void rejectsSelectionWithoutRecipients() {
        CommunicationService service = serviceWith(new FakeSelector(SelectionMode.BY_MEASURE, List.of()));

        assertThatThrownBy(() -> service.send("Oggetto", "Testo", SelectionMode.BY_MEASURE, UUID.randomUUID()))
                .isInstanceOf(InvalidRecipientSelectionException.class);
        verify(communications, never()).save(any());
        verify(receipts, never()).saveAll(any());
    }

    @Test
    void rejectsBlankBodyWithoutSavingAnything() {
        CommunicationService service = serviceWith(new FakeSelector(SelectionMode.ALL_USERS, List.of(caritas)));

        assertThatThrownBy(() -> service.send("Oggetto", " ", SelectionMode.ALL_USERS, null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(communications, never()).save(any());
    }

    @Test
    void receiptsShowNamesFromOrganizationsSortedAndRemovedRecipientsAsPlaceholder() {
        RecipientQueryService recipients = mock(RecipientQueryService.class);
        CommunicationService service = new CommunicationService(
                List.of(new FakeSelector(SelectionMode.ALL_USERS, List.of())), communications, receipts,
                mock(CatalogQueryService.class), recipients, mock(CurrentUserProvider.class));
        Communication c = Communication.create("Oggetto", "Testo", SelectionMode.ALL_USERS, null, Instant.now());
        UUID removedId = UUID.randomUUID();
        when(communications.findById(c.getId())).thenReturn(Optional.of(c));
        when(receipts.findByCommunicationId(c.getId())).thenReturn(List.of(
                ReadReceipt.unread(c.getId(), caritas.id()),
                ReadReceipt.unread(c.getId(), removedId),
                ReadReceipt.unread(c.getId(), rossi.id())));
        when(recipients.findDisplayNamesByIds(Set.of(caritas.id(), rossi.id(), removedId)))
                .thenReturn(Map.of(caritas.id(), caritas.displayName(), rossi.id(), rossi.displayName()));

        SentCommunicationDetailView detail = service.getSentCommunicationDetails(c.getId());

        assertThat(detail.receipts())
                .extracting(ReceiptView::recipientDisplayName)
                .containsExactly("Dr. Rossi", "OPT Caritas Aversa", CommunicationService.REMOVED_RECIPIENT);
    }

    @Test
    void refusesTwoSelectorsForTheSameMode() {
        assertThatThrownBy(() -> serviceWith(
                new FakeSelector(SelectionMode.ALL_USERS, List.of()),
                new FakeSelector(SelectionMode.ALL_USERS, List.of())))
                .isInstanceOf(IllegalStateException.class);
    }
}
