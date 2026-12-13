package util;

import config.Limits;
import exception.InvalidAmountException;
import exception.InvalidInputException;
import exception.TransactionLimitExceededException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/**
 * All input-format rules in one place. Each method either returns the cleaned value
 * or throws an exception whose message tells the user what to fix.
 * Rules that need stored data (like "mobile already registered") live in the services.
 */
public final class Validator {

    // STRICT rejects impossible dates like 31-02-2026 instead of quietly changing them to 28-02.
    // STRICT needs "uuuu" (plain year); "yyyy" (year-of-era) would make every date fail.
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT);

    /** Private constructor: only static helpers here. */
    private Validator() { }

    /** Trims a name and checks it is 2-40 characters of letters and spaces. Returns the cleaned name. */
    public static String validateName(String name) throws InvalidInputException {
        // " +" = one or more spaces: "Ravi   Kumar" is stored as "Ravi Kumar".
        String trimmed = (name == null) ? "" : name.trim().replaceAll(" +", " ");
        if (trimmed.length() < Limits.MIN_NAME_LENGTH || trimmed.length() > Limits.MAX_NAME_LENGTH) {
            throw new InvalidInputException("Name must be " + Limits.MIN_NAME_LENGTH + "-"
                    + Limits.MAX_NAME_LENGTH + " characters long.");
        }
        if (!trimmed.matches("[A-Za-z ]+")) {
            throw new InvalidInputException("Name can contain only letters and spaces.");
        }
        return trimmed;
    }

    /** Checks an Indian mobile number: exactly 10 digits, first digit 6-9. Returns it trimmed. */
    public static String validateMobile(String mobile) throws InvalidInputException {
        String trimmed = (mobile == null) ? "" : mobile.trim();
        if (!trimmed.matches("[6-9][0-9]{9}")) {
            throw new InvalidInputException("Mobile must be 10 digits starting with 6, 7, 8 or 9.");
        }
        return trimmed;
    }

    /** Checks a PIN is exactly 4 digits and not one digit repeated (0000, 1111...). Returns it. */
    public static String validatePin(String pin) throws InvalidInputException {
        if (pin == null || !pin.matches("[0-9]{" + Limits.PIN_LENGTH + "}")) {
            throw new InvalidInputException("PIN must be exactly " + Limits.PIN_LENGTH + " digits.");
        }
        boolean allSame = true;
        for (int i = 1; i < pin.length(); i++) {
            if (pin.charAt(i) != pin.charAt(0)) {
                allSame = false;
            }
        }
        if (allSame) {
            throw new InvalidInputException("PIN cannot be one digit repeated (like 1111). Choose a harder PIN.");
        }
        return pin;
    }

    /**
     * Checks a payment amount is at least the minimum and at most the given per-transaction limit.
     *
     * @param maxPaise the limit for this kind of transaction, taken from config.Limits
     */
    public static void checkAmount(long amountPaise, long maxPaise)
            throws InvalidAmountException, TransactionLimitExceededException {
        if (amountPaise < Limits.MIN_AMOUNT) {
            throw new InvalidAmountException("Amount must be at least " + MoneyUtil.format(Limits.MIN_AMOUNT) + ".");
        }
        if (amountPaise > maxPaise) {
            throw new TransactionLimitExceededException("Amount is above the limit of "
                    + MoneyUtil.format(maxPaise) + " per transaction.");
        }
    }

    /** Checks a category cap or low-balance threshold: 0 is allowed, the maximum is the wallet limit. */
    public static void checkCapOrThreshold(long amountPaise) throws InvalidAmountException {
        if (amountPaise < 0 || amountPaise > Limits.MAX_WALLET_BALANCE) {
            throw new InvalidAmountException("Value must be between " + MoneyUtil.format(0) + " and "
                    + MoneyUtil.format(Limits.MAX_WALLET_BALANCE) + ".");
        }
    }

    /**
     * Trims free text (merchant name, reason, remark) and checks it is 1-50 characters.
     *
     * @param fieldName used in the error message, e.g. "Merchant name"
     */
    public static String validateText(String text, String fieldName) throws InvalidInputException {
        String trimmed = (text == null) ? "" : text.trim();
        if (trimmed.isEmpty() || trimmed.length() > Limits.MAX_TEXT_LENGTH) {
            throw new InvalidInputException(fieldName + " must be 1-" + Limits.MAX_TEXT_LENGTH + " characters.");
        }
        // \p{Cntrl} = invisible control characters (tab, escape...). An escape code hidden in a request
        // reason could otherwise clear or fake text on the parent's screen when it is printed.
        if (trimmed.matches(".*\\p{Cntrl}.*")) {
            throw new InvalidInputException(fieldName + " cannot contain control characters.");
        }
        return trimmed;
    }

    /**
     * Checks a private note on a transaction: 0-100 characters, no control characters.
     *
     * @return the trimmed note, or null if it is blank (a blank note deletes the old one)
     */
    public static String validateNote(String note) throws InvalidInputException {
        String trimmed = (note == null) ? "" : note.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > Limits.MAX_NOTE_LENGTH) {
            throw new InvalidInputException("A note can be at most " + Limits.MAX_NOTE_LENGTH + " characters.");
        }
        if (trimmed.matches(".*\\p{Cntrl}.*")) {
            throw new InvalidInputException("A note cannot contain control characters.");
        }
        return trimmed;
    }

    /** Checks a UPI ID such as "canteen@okaxis" (format only). Returns it trimmed and in lower case. */
    public static String validateUpiId(String upi) throws InvalidInputException {
        String trimmed = (upi == null) ? "" : upi.trim().toLowerCase();
        if (!trimmed.matches("[a-z0-9._-]{2,30}@[a-z]{2,15}")) {
            throw new InvalidInputException("UPI ID must look like name@bank, e.g. canteen@okaxis.");
        }
        return trimmed;
    }

    /** Checks a bank account number: 9-18 digits (format only). Returns it trimmed. */
    public static String validateAccountNumber(String account) throws InvalidInputException {
        String trimmed = (account == null) ? "" : account.trim();
        if (!trimmed.matches("[0-9]{9,18}")) {
            throw new InvalidInputException("Account number must be 9 to 18 digits.");
        }
        return trimmed;
    }

    /** Checks an IFSC code: 4 letters, a zero, then 6 letters or digits, e.g. SBIN0001234. Returns it in capitals. */
    public static String validateIfsc(String ifsc) throws InvalidInputException {
        String trimmed = (ifsc == null) ? "" : ifsc.trim().toUpperCase();
        if (!trimmed.matches("[A-Z]{4}0[A-Z0-9]{6}")) {
            throw new InvalidInputException("IFSC must be 11 characters like SBIN0001234 (5th character is 0).");
        }
        return trimmed;
    }

    /** Parses a date typed as dd-MM-yyyy, e.g. "05-12-2026". */
    public static LocalDate parseDate(String text) throws InvalidInputException {
        try {
            return LocalDate.parse(text == null ? "" : text.trim(), DATE_FORMAT);
        } catch (DateTimeParseException e) {
            // Turn Java's technical message into one the user understands.
            throw new InvalidInputException("Date must be a real date in dd-MM-yyyy format, e.g. 05-12-2026.");
        }
    }

    /** Checks that a date range is not backwards (start must be on or before end). */
    public static void checkDateRange(LocalDate start, LocalDate end) throws InvalidInputException {
        if (start.isAfter(end)) {
            throw new InvalidInputException("Start date must be on or before the end date.");
        }
    }
}
