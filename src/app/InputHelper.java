package app;

import config.Limits;
import exception.InvalidAmountException;
import exception.InvalidInputException;
import util.MoneyUtil;
import util.Validator;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.NoSuchElementException;
import java.util.Scanner;

/**
 * ALL keyboard input goes through this class, using ONE shared Scanner.
 * Every reader keeps asking until the input has the right FORMAT, so bad typing never crashes the app.
 * Business rules (limits, duplicate mobile...) are checked later by the services.
 */
public class InputHelper {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MM-uuuu");

    private final Scanner scanner;

    /** @param scanner the one Scanner on System.in, created once in Main */
    public InputHelper(Scanner scanner) {
        this.scanner = scanner;
    }

    /**
     * Shows the prompt and reads one line, trimmed. A blank line gives "".
     *
     * @throws NoSuchElementException if the input has ended (e.g. Ctrl+Z / end of piped input); Main saves and exits
     */
    public String readLine(String prompt) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            throw new NoSuchElementException("input ended");
        }
        return scanner.nextLine().trim();
    }

    /** Reads a whole number from min to max, re-prompting on letters, decimals or out-of-range numbers. */
    public int readInt(String prompt, int min, int max) {
        while (true) {
            Integer value = parseInRange(readLine(prompt), min, max);
            if (value != null) {
                return value;
            }
            System.out.println("  Please enter a whole number from " + min + " to " + max + ".");
        }
    }

    /**
     * Reads a menu choice from 0 to max. secretChoice (e.g. 99 for the hidden demo option) is also
     * accepted but never shown in the error message. Pass 0 when a menu has no secret option.
     */
    public int readMenuChoice(int max, int secretChoice) {
        while (true) {
            String text = readLine("Choose an option: ");
            if (text.equals(String.valueOf(secretChoice))) {
                return secretChoice;
            }
            Integer value = parseInRange(text, 0, max);
            if (value != null) {
                return value;
            }
            System.out.println("  Please enter a number from the menu (0 to " + max + ").");
        }
    }

    /** Reads an amount like 250 or 250.50 and returns it in paise. Limits are checked later by the services. */
    public long readAmount(String prompt) {
        while (true) {
            try {
                return MoneyUtil.toPaise(readLine(prompt));
            } catch (InvalidAmountException e) {
                System.out.println("  " + e.getMessage());
            }
        }
    }

    /**
     * Reads a 4-digit PIN (format only; the services check the rest).
     * Note: a plain console cannot hide what is typed; real apps mask the PIN.
     */
    public String readPin(String prompt) {
        while (true) {
            String pin = readLine(prompt);
            if (pin.matches("[0-9]{" + Limits.PIN_LENGTH + "}")) {
                return pin;
            }
            System.out.println("  PIN must be exactly " + Limits.PIN_LENGTH + " digits.");
        }
    }

    /** Reads text that is not blank. Length rules are checked by the services. */
    public String readNonBlank(String prompt) {
        while (true) {
            String text = readLine(prompt);
            if (!text.isEmpty()) {
                return text;
            }
            System.out.println("  This cannot be empty.");
        }
    }

    /** Reads y/yes or n/no (any case) and returns true for yes. */
    public boolean readYesNo(String prompt) {
        while (true) {
            String answer = readLine(prompt).toLowerCase();
            if (answer.equals("y") || answer.equals("yes")) {
                return true;
            }
            if (answer.equals("n") || answer.equals("no")) {
                return false;
            }
            System.out.println("  Please type y or n.");
        }
    }

    /** Reads a date in dd-MM-yyyy format, or returns null if the line is left blank (= no date filter). */
    public LocalDate readDateOrBlank(String prompt) {
        while (true) {
            String text = readLine(prompt);
            if (text.isEmpty()) {
                return null;
            }
            try {
                return Validator.parseDate(text);
            } catch (InvalidInputException e) {
                System.out.println("  " + e.getMessage());
            }
        }
    }

    /** Reads a month as MM-yyyy (e.g. 12-2026); a blank line means the current month. */
    public YearMonth readMonth(String prompt) {
        while (true) {
            String text = readLine(prompt);
            if (text.isEmpty()) {
                return YearMonth.now();
            }
            try {
                return YearMonth.parse(text, MONTH_FORMAT);
            } catch (DateTimeParseException e) {   // Java's own exception for text that is not a valid date
                System.out.println("  Month must look like 12-2026 (MM-yyyy).");
            }
        }
    }

    /**
     * Lists the options numbered from 1 (plus "0 = Any" if allowAny) and reads a choice.
     *
     * @return the chosen option's position in the array (0-based), or -1 for "Any"
     */
    public int readOption(String title, Object[] options, boolean allowAny) {
        System.out.println(title);
        if (allowAny) {
            System.out.println("  0. Any");
        }
        for (int i = 0; i < options.length; i++) {
            System.out.println("  " + (i + 1) + ". " + options[i]);
        }
        int choice = readInt("Your choice: ", allowAny ? 0 : 1, options.length);
        return choice - 1;   // menu numbers start at 1, array positions at 0; "Any" (0) becomes -1
    }

    // Returns the number if the text is a whole number in range, otherwise null.
    private Integer parseInRange(String text, int min, int max) {
        try {
            int value = Integer.parseInt(text);
            return (value >= min && value <= max) ? value : null;
        } catch (NumberFormatException e) {   // letters, decimals, empty text or a number too big for an int
            return null;
        }
    }
}
