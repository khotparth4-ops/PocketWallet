package util;

import exception.InvalidAmountException;

import java.util.Locale;

/**
 * Converts money between what people type/read ("1,250.50") and what the app stores (125050 paise).
 *
 * Why paise in a long, not rupees in a double?
 * A double cannot store most decimals exactly: 0.1 + 0.2 gives 0.30000000000000004.
 * Over many transactions those tiny errors add up and balances stop matching.
 * Whole paise in a long are exact integers, so every sum is exact.
 */
public final class MoneyUtil {

    /** The rupee sign, written as a Unicode escape so this file compiles the same in any editor encoding. */
    public static final String RUPEE_SIGN = "₹";
    public static final long PAISE_PER_RUPEE = 100;

    /** Private constructor: only static helpers here. */
    private MoneyUtil() { }

    /**
     * Converts typed text such as "250", "250.5", "250.50" or "1,000" into paise (25000, 25050, 25050, 100000).
     * Commas must group digits properly, ending in a group of 3: "1,000", the Indian "1,00,000" and
     * "1,000,000" work. "1,5" is REJECTED: someone used to a decimal comma means Rs 1.50, not Rs 15.
     * Checks only the FORMAT; whether the amount is allowed is checked by Validator.checkAmount.
     *
     * @throws InvalidAmountException if the text is not a plain non-negative number with at most 2 decimals
     */
    public static long toPaise(String text) throws InvalidAmountException {
        String t = (text == null) ? "" : text.trim();
        if (t.startsWith("-")) {
            throw new InvalidAmountException("Amount cannot be negative.");
        }
        if (t.matches("[0-9]{1,3}(,[0-9]{2,3})*,[0-9]{3}(\\.[0-9]*)?")) {
            t = t.replace(",", "");   // well-grouped commas only; "1,5", ",100" or "1,,0" stay and fail below
        }
        if (t.matches("[0-9]{10,}.*")) {
            throw new InvalidAmountException("Amount is too large.");
        }
        // At most 9 digits before the point, so the paise value always fits in a long (no overflow).
        if (!t.matches("[0-9]{1,9}(\\.[0-9]{1,2})?")) {
            throw new InvalidAmountException("Enter a number like 250, 1,000 or 250.50 (at most 2 decimal places).");
        }
        String[] parts = t.split("\\.");
        long rupees = Long.parseLong(parts[0]);
        long paise = 0;
        if (parts.length == 2) {
            // "250.5" means 50 paise, not 5 paise, so pad a single digit with a zero.
            String decimals = parts[1].length() == 1 ? parts[1] + "0" : parts[1];
            paise = Long.parseLong(decimals);
        }
        return rupees * PAISE_PER_RUPEE + paise;
    }

    /** Formats paise for display: 125050 becomes "₹1,250.50". */
    public static String format(long paise) {
        String sign = paise < 0 ? "-" : "";
        long abs = Math.abs(paise);
        // Locale.ENGLISH fixes the comma as the thousands separator on every computer.
        return sign + RUPEE_SIGN + String.format(Locale.ENGLISH, "%,d.%02d",
                abs / PAISE_PER_RUPEE, abs % PAISE_PER_RUPEE);
    }
}
