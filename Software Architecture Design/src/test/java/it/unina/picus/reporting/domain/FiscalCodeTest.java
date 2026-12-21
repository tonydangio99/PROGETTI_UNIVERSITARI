package it.unina.picus.reporting.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class FiscalCodeTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "MRTMTT25D09F205Z",  // example of a valid code
            "RSSMRA80A01F839W",  // man, born on the 1st
            "RSSMRA80A41F839A",  // woman: day of birth + 40
            "RSSMRA80A01F8P9I",  // omocodia: one digit replaced by a letter (3 -> P)
            "RSSMRAULALMFUPVF"   // omocodia: all seven digits replaced
    })
    void acceptsCodesWithTheRightCheckCharacter(String code) {
        assertThat(FiscalCode.isValid(code)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "RSSMRA80A01F839X",  // man: wrong check character
            "RSSMRA80A01F893W",  // man: two digits swapped, the check character no longer matches
            "RSSMRA80A41F839W",  // woman: check character of the man's code
            "RSSMRA80A01F8P9W",  // omocodia: check character of the original code
            "RSSMRAULALMFUPVA",  // full omocodia: wrong check character
            "RSSMRA8WA01F839W",  // W is not one of the letters that can replace a digit
            "RSSMRA80Z01F839W",  // Z is not a month letter
            "RSSMRA80A01F839",   // 15 characters
            "RSSMRA80A01F839WX", // 17 characters
            "12345678901",       // 11 digits (entities, temporary codes): not a person's code
            "RSSMRA80A01F83?W"   // symbol
    })
    void rejectsMalformedCodesOrWrongCheckCharacter(String code) {
        assertThat(FiscalCode.isValid(code)).isFalse();
    }

    @Test
    void computesTheCheckCharacter() {
        assertThat(FiscalCode.checkCharacter("MRTMTT25D09F205")).isEqualTo('Z');
    }
}
