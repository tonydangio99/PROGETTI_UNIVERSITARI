package it.unina.picus.reporting.domain;

import java.util.regex.Pattern;

/**
 * Validation of an Italian personal fiscal code (16 characters, DM 12/03/1974): structure,
 * including the letters that replace digits for omocodia, and the final check character.
 */
final class FiscalCode {

    private static final Pattern STRUCTURE = Pattern.compile(
            "[A-Z]{6}[0-9LMNPQRSTUV]{2}[ABCDEHLMPRST][0-9LMNPQRSTUV]{2}[A-Z][0-9LMNPQRSTUV]{3}[A-Z]");

    /** Value of each character in an odd position (1st, 3rd, ...), indexed by digit or letter. */
    private static final int[] ODD = {
            1, 0, 5, 7, 9, 13, 15, 17, 19, 21, 2, 4, 18, 20, 11, 3, 6, 8, 12, 14, 16, 10, 22, 25, 24, 23};

    private FiscalCode() {
    }

    /** {@code code} must already be trimmed and upper case (see {@link PersonalData}). */
    static boolean isValid(String code) {
        return STRUCTURE.matcher(code).matches() && checkCharacter(code) == code.charAt(15);
    }

    static char checkCharacter(String code) {
        int sum = 0;
        for (int i = 0; i < 15; i++) {
            char c = code.charAt(i);
            int index = Character.isDigit(c) ? c - '0' : c - 'A';
            // Positions are counted from 1, so index 0 is the first (odd) position.
            sum += i % 2 == 0 ? ODD[index] : index;
        }
        return (char) ('A' + sum % 26);
    }
}
