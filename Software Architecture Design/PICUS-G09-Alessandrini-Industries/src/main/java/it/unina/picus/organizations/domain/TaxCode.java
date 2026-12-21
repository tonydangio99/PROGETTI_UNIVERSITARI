package it.unina.picus.organizations.domain;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Value Object per Codice Fiscale (16 caratteri alfanumerici con check digit D.M. 12/03/1974,
 * inclusa omocodia) e Partita IVA / CF numerico (11 cifre con cifra di controllo) (ADR-022).
 */
public final class TaxCode {

    private static final Pattern CF_PATTERN = Pattern.compile(
            "^[A-Z]{6}[0-9LMNPQRSTUV]{2}[ABCDEHLMPRST][0-9LMNPQRSTUV]{2}[A-Z][0-9LMNPQRSTUV]{3}[A-Z]$");
    private static final Pattern PIVA_PATTERN = Pattern.compile("^[0-9]{11}$");

    private static final Map<Character, Integer> ODD_VALUES = Map.ofEntries(
            Map.entry('0', 1), Map.entry('1', 0), Map.entry('2', 5), Map.entry('3', 7), Map.entry('4', 9),
            Map.entry('5', 13), Map.entry('6', 15), Map.entry('7', 17), Map.entry('8', 19), Map.entry('9', 21),
            Map.entry('A', 1), Map.entry('B', 0), Map.entry('C', 5), Map.entry('D', 7), Map.entry('E', 9),
            Map.entry('F', 13), Map.entry('G', 15), Map.entry('H', 17), Map.entry('I', 19), Map.entry('J', 21),
            Map.entry('K', 2), Map.entry('L', 4), Map.entry('M', 18), Map.entry('N', 20), Map.entry('O', 11),
            Map.entry('P', 3), Map.entry('Q', 6), Map.entry('R', 8), Map.entry('S', 12), Map.entry('T', 14),
            Map.entry('U', 16), Map.entry('V', 10), Map.entry('W', 22), Map.entry('X', 25), Map.entry('Y', 24),
            Map.entry('Z', 23)
    );

    private final String value;

    private TaxCode(String value) {
        this.value = value;
    }

    public static TaxCode of(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Il Codice Fiscale / Partita IVA è obbligatorio");
        }
        String normalized = raw.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);

        if (CF_PATTERN.matcher(normalized).matches()) {
            char expectedCheck = computeCfCheckChar(normalized.substring(0, 15));
            if (normalized.charAt(15) != expectedCheck) {
                throw new IllegalArgumentException("Codice Fiscale non valido: carattere di controllo errato");
            }
            return new TaxCode(normalized);
        }

        if (PIVA_PATTERN.matcher(normalized).matches()) {
            if (!isValidPartitaIvaCheckDigit(normalized)) {
                throw new IllegalArgumentException("Partita IVA / Codice Fiscale numerico non valido: cifra di controllo errata");
            }
            return new TaxCode(normalized);
        }

        throw new IllegalArgumentException(
                "Formato Codice Fiscale (16 caratteri) o Partita IVA (11 cifre) non valido");
    }

    public static char computeCfCheckChar(String first15) {
        if (first15 == null || first15.length() != 15) {
            throw new IllegalArgumentException("Prefisso di 15 caratteri non valido");
        }
        int sum = 0;
        for (int i = 0; i < 15; i++) {
            char c = first15.charAt(i);
            if ((i + 1) % 2 == 1) {
                Integer oddVal = ODD_VALUES.get(c);
                if (oddVal == null) {
                    throw new IllegalArgumentException("Carattere non valido nel Codice Fiscale: " + c);
                }
                sum += oddVal;
            } else {
                if (c >= '0' && c <= '9') {
                    sum += (c - '0');
                } else if (c >= 'A' && c <= 'Z') {
                    sum += (c - 'A');
                } else {
                    throw new IllegalArgumentException("Carattere non valido nel Codice Fiscale: " + c);
                }
            }
        }
        return (char) ('A' + (sum % 26));
    }

    private static boolean isValidPartitaIvaCheckDigit(String digits) {
        int sum = 0;
        for (int i = 0; i < 10; i++) {
            int d = digits.charAt(i) - '0';
            if ((i + 1) % 2 == 1) {
                sum += d;
            } else {
                int doubled = d * 2;
                sum += (doubled > 9) ? (doubled - 9) : doubled;
            }
        }
        int expectedCheck = (10 - (sum % 10)) % 10;
        return (digits.charAt(10) - '0') == expectedCheck;
    }

    public String value() {
        return value;
    }

    @Override
    public String toString() {
        return value;
    }

    @Override
    public boolean equals(Object o) {
        return (o instanceof TaxCode other) && Objects.equals(value, other.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(value);
    }
}
