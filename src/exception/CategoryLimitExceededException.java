package exception;

/** Thrown when a student's spend would cross this month's category cap. */
public class CategoryLimitExceededException extends WalletException {

    /** @param message text shown directly to the user */
    public CategoryLimitExceededException(String message) {
        super(message);
    }
}
