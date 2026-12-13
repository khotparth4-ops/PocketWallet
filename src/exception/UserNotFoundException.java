package exception;

/** Thrown when no user exists for a mobile number or user ID. */
public class UserNotFoundException extends WalletException {

    /** @param message text shown directly to the user */
    public UserNotFoundException(String message) {
        super(message);
    }
}
