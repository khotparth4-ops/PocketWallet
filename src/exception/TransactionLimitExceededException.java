package exception;

/** Thrown when one transaction is above its per-transaction limit (see config.Limits). */
public class TransactionLimitExceededException extends WalletException {

    /** @param message text shown directly to the user */
    public TransactionLimitExceededException(String message) {
        super(message);
    }
}
