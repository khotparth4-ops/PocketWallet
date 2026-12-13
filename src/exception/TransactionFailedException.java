package exception;

/** Thrown when a transfer failed part-way and was rolled back. */
public class TransactionFailedException extends WalletException {

    /** @param message text shown directly to the user */
    public TransactionFailedException(String message) {
        super(message);
    }
}
