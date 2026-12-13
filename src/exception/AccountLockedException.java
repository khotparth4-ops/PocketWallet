package exception;

/** Thrown when the account is locked after too many wrong PINs. */
public class AccountLockedException extends WalletException {

    /** @param message text shown directly to the user */
    public AccountLockedException(String message) {
        super(message);
    }
}
