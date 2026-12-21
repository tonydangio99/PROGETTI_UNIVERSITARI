package it.unina.picus.communications.application;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RecipientSelectorsTest {

    private final RecipientQueryService recipients = mock(RecipientQueryService.class);
    private final CatalogQueryService catalog = mock(CatalogQueryService.class);

    private final RecipientDto caritas = new RecipientDto(UUID.randomUUID(), "OPT Caritas Aversa", RecipientType.OPT);
    private final RecipientDto rossi = new RecipientDto(UUID.randomUUID(), "Dr. Rossi", RecipientType.OPERATORE);

    @Test
    void allUsersReturnsEveryActiveRecipient() {
        when(recipients.findAllActive()).thenReturn(List.of(caritas, rossi));

        assertThat(new AllUsersSelector(recipients).resolve(null)).containsExactly(caritas, rossi);
    }

    @Test
    void byMeasureReturnsProvidersOfAnActiveMeasure() {
        UUID measureId = UUID.randomUUID();
        when(catalog.findById(measureId)).thenReturn(Optional.of(
                new MeasureDto(measureId, "Sostegno Psicologico", "Salute", "", true)));
        when(recipients.findActiveByMeasure(measureId)).thenReturn(List.of(rossi));

        assertThat(new ByMeasureSelector(recipients, catalog).resolve(measureId)).containsExactly(rossi);
    }

    @Test
    void byMeasureRejectsMissingMeasure() {
        assertThatThrownBy(() -> new ByMeasureSelector(recipients, catalog).resolve(null))
                .isInstanceOf(InvalidRecipientSelectionException.class);
    }

    @Test
    void byMeasureRejectsInactiveOrUnknownMeasure() {
        UUID inactive = UUID.randomUUID();
        UUID unknown = UUID.randomUUID();
        when(catalog.findById(inactive)).thenReturn(Optional.of(
                new MeasureDto(inactive, "Vecchia misura", "", "", false)));
        when(catalog.findById(unknown)).thenReturn(Optional.empty());
        ByMeasureSelector selector = new ByMeasureSelector(recipients, catalog);

        assertThatThrownBy(() -> selector.resolve(inactive)).isInstanceOf(InvalidRecipientSelectionException.class);
        assertThatThrownBy(() -> selector.resolve(unknown)).isInstanceOf(InvalidRecipientSelectionException.class);
        verify(recipients, never()).findActiveByMeasure(any());
    }

    @Test
    void singleUserReturnsTheChosenRecipient() {
        when(recipients.findByUserId(caritas.id())).thenReturn(Optional.of(caritas));

        assertThat(new SingleUserSelector(recipients).resolve(caritas.id())).containsExactly(caritas);
    }

    @Test
    void singleUserRejectsMissingOrUnknownRecipient() {
        UUID unknown = UUID.randomUUID();
        when(recipients.findByUserId(unknown)).thenReturn(Optional.empty());
        SingleUserSelector selector = new SingleUserSelector(recipients);

        assertThatThrownBy(() -> selector.resolve(null)).isInstanceOf(InvalidRecipientSelectionException.class);
        assertThatThrownBy(() -> selector.resolve(unknown)).isInstanceOf(InvalidRecipientSelectionException.class);
    }
}
