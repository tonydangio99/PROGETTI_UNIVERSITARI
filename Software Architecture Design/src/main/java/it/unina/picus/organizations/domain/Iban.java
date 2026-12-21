package it.unina.picus.organizations.domain;

import java.math.BigInteger;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Value Object per validazione e normalizzazione IBAN (ISO 13616 / mod-97-10) (ADR-022).
 */
public final class Iban {

    private static final Pattern IBAN_PATTERN = Pattern.compile("^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$");

    private final String value;

    private Iban(String value) {
        this.value = value;
    }

    public static Iban of(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("L'IBAN è obbligatorio per gli operatori pagati dal Banco");
        }
        String normalized = raw.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (!IBAN_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Formato IBAN non valido");
        }
        if (normalized.startsWith("IT") && normalized.length() != 27) {
            throw new IllegalArgumentException("L'IBAN italiano deve essere composto da 27 caratteri");
        }
        if (!passesMod97(normalized)) {
            throw new IllegalArgumentException("IBAN non valido: codice di controllo errato");
        }
        return new Iban(normalized);
    }

    private static boolean passesMod97(String iban) {
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        StringBuilder numeric = new StringBuilder(rearranged.length() * 2);
        for (int i = 0; i < rearranged.length(); i++) {
            char c = rearranged.charAt(i);
            if (c >= '0' && c <= '9') {
                numeric.append(c);
            } else {
                numeric.append(c - 'A' + 10);
            }
        }
        return new BigInteger(numeric.toString()).mod(BigInteger.valueOf(97)).intValue() == 1;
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
        return (o instanceof Iban other) && Objects.equals(value, other.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(value);
    }
}
