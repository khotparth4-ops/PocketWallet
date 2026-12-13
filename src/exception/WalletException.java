package exception;

/**
 * Base class for every business-rule error in the app.
 *
 * It is a CHECKED exception (extends Exception, not RuntimeException): the compiler forces
 * every caller to either catch it or declare it with "throws". That suits errors a user can
 * cause and recover from (wrong PIN, low balance), because the menus must show a friendly message.
 * Catching WalletException in one place catches all of its subclasses (polymorphism).
 */
public class WalletException extends Exception {

    /** @param message text shown directly to the user, so keep it friendly */
    public WalletException(String message) {
        super(message);
    }
}
