package exception;

/** Thrown when a parent tries to add more children than config.Limits allows. */
public class ChildLimitExceededException extends WalletException {

    /** @param message text shown directly to the user */
    public ChildLimitExceededException(String message) {
        super(message);
    }
}
