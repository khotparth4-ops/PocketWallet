package exception;

/** Thrown when a wallet does not have enough money for a debit. */
public class InsufficientBalanceException extends WalletException {

    /** @param message text shown directly to the user */
    public InsufficientBalanceException(String message) {
        super(message);
    }
}
