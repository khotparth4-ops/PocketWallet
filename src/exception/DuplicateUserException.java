package exception;

/** Thrown when registering a mobile number that is already used. */
public class DuplicateUserException extends WalletException {

    /** @param message text shown directly to the user */
    public DuplicateUserException(String message) {
        super(message);
    }
}
