package exception;

/** Thrown when typed input (name, mobile, PIN, text, date) breaks a validation rule. */
public class InvalidInputException extends WalletException {

    /** @param message text shown directly to the user */
    public InvalidInputException(String message) {
        super(message);
    }
}
