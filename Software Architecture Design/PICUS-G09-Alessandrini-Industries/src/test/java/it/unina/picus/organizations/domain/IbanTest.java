package it.unina.picus.organizations.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IbanTest {

    @Test
    void acceptsValidItalianIbanWithSpaces() {
        Iban iban = Iban.of("IT60 X054 2811 1010 0000 0123 456");
        assertThat(iban.value()).isEqualTo("IT60X0542811101000000123456");
    }

    @Test
    void rejectsInvalidMod97Checksum() {
        assertThatThrownBy(() -> Iban.of("IT61X0542811101000000123456"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("controllo");
    }

    @Test
    void rejectsItalianIbanWithWrongLength() {
        assertThatThrownBy(() -> Iban.of("IT60X05428111010000001234"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
