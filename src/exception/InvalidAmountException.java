package exception;

/** Thrown when an amount is not a valid positive number with at most 2 decimals. */
public class InvalidAmountException extends WalletException {

    /** @param message text shown directly to the user */
    public InvalidAmountException(String message) {
        super(message);
    }
}
