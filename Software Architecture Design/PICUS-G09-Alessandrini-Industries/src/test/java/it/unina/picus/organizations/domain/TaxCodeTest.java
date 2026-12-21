package it.unina.picus.organizations.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaxCodeTest {

    @Test
    void acceptsValidCodiceFiscaleAndNormalizesCaseAndSpaces() {
        TaxCode cf = TaxCode.of("  rssmra85e15h501v ");
        assertThat(cf.value()).isEqualTo("RSSMRA85E15H501V");
    }

    @Test
    void acceptsValidPartitaIva() {
        TaxCode piva = TaxCode.of("97075370151");
        assertThat(piva.value()).isEqualTo("97075370151");
    }

    @Test
    void rejectsCodiceFiscaleWithWrongCheckCharacter() {
        assertThatThrownBy(() -> TaxCode.of("RSSMRA85E15H501A"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("carattere di controllo");
    }

    @Test
    void rejectsPartitaIvaWithWrongCheckDigit() {
        assertThatThrownBy(() -> TaxCode.of("00111220159"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cifra di controllo");
    }

    @Test
    void rejectsMalformedStrings() {
        assertThatThrownBy(() -> TaxCode.of("ABC123"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
