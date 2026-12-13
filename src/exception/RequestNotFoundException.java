package exception;

/** Thrown when a money request ID does not exist. */
public class RequestNotFoundException extends WalletException {

    /** @param message text shown directly to the user */
    public RequestNotFoundException(String message) {
        super(message);
    }
}
