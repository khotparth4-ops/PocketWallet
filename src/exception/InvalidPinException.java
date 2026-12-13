package exception;

/** Thrown when a PIN is wrong at login or PIN change. */
public class InvalidPinException extends WalletException {

    /** @param message text shown directly to the user */
    public InvalidPinException(String message) {
        super(message);
    }
}
