package exception;

/** Thrown when a user acts on data that is not theirs (e.g. another parent's child). */
public class UnauthorizedActionException extends WalletException {

    /** @param message text shown directly to the user */
    public UnauthorizedActionException(String message) {
        super(message);
    }
}
