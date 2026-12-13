package exception;

/** Thrown when a credit would push a wallet above the maximum allowed balance. */
public class WalletLimitExceededException extends WalletException {

    /** @param message text shown directly to the user */
    public WalletLimitExceededException(String message) {
        super(message);
    }
}
