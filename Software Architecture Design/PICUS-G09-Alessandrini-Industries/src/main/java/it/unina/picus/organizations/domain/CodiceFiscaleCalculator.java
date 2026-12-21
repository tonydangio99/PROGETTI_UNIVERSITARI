package it.unina.picus.organizations.domain;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Calcolo automatico del Codice Fiscale italiano (D.M. 12/03/1974) dai dati anagrafici (ADR-022).
 */
@Component
public class CodiceFiscaleCalculator {

    private static final char[] MONTH_CODES = {
            'A', 'B', 'C', 'D', 'E', 'H', 'L', 'M', 'P', 'R', 'S', 'T'
    };
    private static final Pattern BELFIORE_PATTERN = Pattern.compile("^[A-Z][0-9]{3}$");

    private final CadastralCodeResolver cadastralCodeResolver;

    public CodiceFiscaleCalculator(CadastralCodeResolver cadastralCodeResolver) {
        this.cadastralCodeResolver = cadastralCodeResolver;
    }

    public TaxCode calculate(String firstName,
                             String lastName,
                             String gender,
                             LocalDate birthDate,
                             String birthPlace) {
        if (firstName == null || firstName.isBlank()) {
            throw new IllegalArgumentException("Il nome è obbligatorio per calcolare il Codice Fiscale");
        }
        if (lastName == null || lastName.isBlank()) {
            throw new IllegalArgumentException("Il cognome è obbligatorio per calcolare il Codice Fiscale");
        }
        if (gender == null || (!"M".equalsIgnoreCase(gender.trim()) && !"F".equalsIgnoreCase(gender.trim()))) {
            throw new IllegalArgumentException("Il sesso deve essere M o F");
        }
        Objects.requireNonNull(birthDate, "La data di nascita è obbligatoria");
        if (birthDate.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("La data di nascita non può essere nel futuro");
        }
        if (birthPlace == null || birthPlace.isBlank()) {
            throw new IllegalArgumentException("Il luogo di nascita è obbligatorio");
        }

        String normalizedPlace = birthPlace.trim().toUpperCase(Locale.ROOT);
        String belfiore = BELFIORE_PATTERN.matcher(normalizedPlace).matches()
                ? normalizedPlace
                : cadastralCodeResolver.resolveBelfioreCode(birthPlace)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Comune o Stato estero di nascita non riconosciuto: " + birthPlace
                                    + " (puoi anche inserire il codice catastale a 4 caratteri, es. F839)"));

        String surnamePart = encodeLastName(lastName);
        String namePart = encodeFirstName(firstName);
        String yearPart = String.format("%02d", birthDate.getYear() % 100);
        char monthPart = MONTH_CODES[birthDate.getMonthValue() - 1];
        int day = birthDate.getDayOfMonth() + ("F".equalsIgnoreCase(gender.trim()) ? 40 : 0);
        String dayPart = String.format("%02d", day);

        String first15 = surnamePart + namePart + yearPart + monthPart + dayPart + belfiore;
        char check = TaxCode.computeCfCheckChar(first15);
        return TaxCode.of(first15 + check);
    }

    static String encodeLastName(String lastName) {
        String letters = normalizeLetters(lastName);
        StringBuilder consonants = new StringBuilder();
        StringBuilder vowels = new StringBuilder();
        for (int i = 0; i < letters.length(); i++) {
            char c = letters.charAt(i);
            if (isVowel(c)) {
                vowels.append(c);
            } else {
                consonants.append(c);
            }
        }
        String combined = consonants.toString() + vowels + "XXX";
        return combined.substring(0, 3);
    }

    static String encodeFirstName(String firstName) {
        String letters = normalizeLetters(firstName);
        StringBuilder consonants = new StringBuilder();
        StringBuilder vowels = new StringBuilder();
        for (int i = 0; i < letters.length(); i++) {
            char c = letters.charAt(i);
            if (isVowel(c)) {
                vowels.append(c);
            } else {
                consonants.append(c);
            }
        }
        if (consonants.length() >= 4) {
            return "" + consonants.charAt(0) + consonants.charAt(2) + consonants.charAt(3);
        }
        String combined = consonants.toString() + vowels + "XXX";
        return combined.substring(0, 3);
    }

    private static String normalizeLetters(String input) {
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toUpperCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(decomposed.length());
        for (int i = 0; i < decomposed.length(); i++) {
            char c = decomposed.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean isVowel(char c) {
        return c == 'A' || c == 'E' || c == 'I' || c == 'O' || c == 'U';
    }
}
