package it.unina.picus.communications.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CommunicationTest {

    @Test
    void createsCommunicationWithTrimmedContent() {
        UUID measureId = UUID.randomUUID();
        Communication c = Communication.create("  Aggiornamento Linee Guida ", " Testo ",
                SelectionMode.BY_MEASURE, measureId, Instant.EPOCH);

        assertThat(c.getId()).isNotNull();
        assertThat(c.getSubject()).isEqualTo("Aggiornamento Linee Guida");
        assertThat(c.getBody()).isEqualTo("Testo");
        assertThat(c.getSelectionMode()).isEqualTo(SelectionMode.BY_MEASURE);
        assertThat(c.getSelectionTargetId()).isEqualTo(measureId);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rejectsBlankSubject(String subject) {
        assertThatThrownBy(() -> Communication.create(subject, "Testo", SelectionMode.ALL_USERS, null, Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rejectsBlankBody(String body) {
        assertThatThrownBy(() -> Communication.create("Oggetto", body, SelectionMode.ALL_USERS, null, Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
