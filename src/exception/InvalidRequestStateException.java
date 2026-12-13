package exception;

/** Thrown when approving or rejecting a request that is no longer PENDING. */
public class InvalidRequestStateException extends WalletException {

    /** @param message text shown directly to the user */
    public InvalidRequestStateException(String message) {
        super(message);
    }
}
