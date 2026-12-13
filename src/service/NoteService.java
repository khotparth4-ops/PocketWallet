package service;

import exception.InvalidInputException;
import exception.UnauthorizedActionException;
import model.Transaction;
import model.User;
import util.Validator;

/**
 * Private notes on transactions. Each user writes their OWN note; nobody else can read it, not even the
 * parent. The note is stored inside the User object (User.setPrivateNote), never in the shared ledger,
 * so the ledger stays immutable and privacy does not depend on any screen remembering to hide something.
 */
public class NoteService {

    private final DataStore store;
    private final ReportService reports;

    /** @param reports gives the "who may see this transaction" rule */
    public NoteService(DataStore store, ReportService reports) {
        this.store = store;
        this.reports = reports;
    }

    /**
     * Writes, changes or (with blank text) deletes the user's private note on one of their transactions.
     *
     * @throws InvalidInputException       if the note is longer than 100 characters or the transaction does not exist
     * @throws UnauthorizedActionException if the transaction is not in the user's records
     */
    public void setNote(User user, String txnId, String text)
            throws InvalidInputException, UnauthorizedActionException {
        Transaction t = store.findTransaction(txnId);
        if (t == null) {
            throw new InvalidInputException("Transaction " + txnId + " does not exist.");
        }
        if (!reports.isVisibleTo(user, t)) {
            throw new UnauthorizedActionException("You can only write notes on your own records.");
        }
        user.setPrivateNote(txnId, Validator.validateNote(text));   // null (blank) deletes the note
    }

    /** @return the user's own note on that transaction, or null */
    public String getNote(User user, String txnId) {
        return user.getPrivateNote(txnId);
    }
}
