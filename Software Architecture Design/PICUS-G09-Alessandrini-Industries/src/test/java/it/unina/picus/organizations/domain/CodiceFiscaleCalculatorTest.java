package it.unina.picus.organizations.domain;

import it.unina.picus.organizations.infrastructure.CadastralCodeRegistry;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CodiceFiscaleCalculatorTest {

    private final CodiceFiscaleCalculator calculator = new CodiceFiscaleCalculator(new CadastralCodeRegistry());

    @Test
    void calculatesCodiceFiscaleForMaleBornInRome() {
        TaxCode cf = calculator.calculate("Mario", "Rossi", "M", LocalDate.of(1985, 5, 15), "Roma");
        assertThat(cf.value()).isEqualTo("RSSMRA85E15H501V");
    }

    @Test
    void calculatesCodiceFiscaleForFemaleBornInNaplesAdding40ToDay() {
        TaxCode cf = calculator.calculate("Giulia", "Bianchi", "F", LocalDate.of(1990, 8, 22), "Napoli (NA)");
        assertThat(cf.value()).isEqualTo("BNCGLI90M62F839E");
    }

    @Test
    void selectsFirstThirdAndFourthConsonantWhenFirstNameHasFourOrMoreConsonants() {
        // Riccardo -> R C C R D -> R C R
        TaxCode cf = calculator.calculate("Riccardo", "Esposito", "M", LocalDate.of(1992, 1, 10), "F839");
        assertThat(cf.value()).startsWith("SPSRCR92A10F839");
    }

    @Test
    void rejectsUnknownBirthPlace() {
        assertThatThrownBy(() -> calculator.calculate("Mario", "Rossi", "M", LocalDate.of(1985, 5, 15), "CittaInesistente"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
