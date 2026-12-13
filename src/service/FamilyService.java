package service;

import exception.InvalidInputException;
import exception.InvalidRequestStateException;
import exception.WalletException;
import model.MoneyRequest;
import model.NotificationType;
import model.Parent;
import model.RequestStatus;
import model.Student;
import util.MoneyUtil;
import util.Validator;

/**
 * Changes to a family that a parent makes AFTER a child's account exists: renaming the child and
 * removing the child's account. Both ask for the parent's PIN again, because they cannot be undone easily.
 */
public class FamilyService {

    private final DataStore store;
    private final NotificationService notifier;
    private final TransactionService transactions;

    /** @param transactions used to return a removed child's balance to the parent */
    public FamilyService(DataStore store, NotificationService notifier, TransactionService transactions) {
        this.store = store;
        this.notifier = notifier;
        this.transactions = transactions;
    }

    /**
     * Renames a child. The ledger stores user IDs, not names, so old history shows the new name automatically.
     *
     * @throws exception.InvalidPinException / AccountLockedException if the parent's PIN is wrong
     * @throws InvalidInputException if the new name breaks the name rules or is the same as now
     */
    public void renameChild(Parent parent, String childId, String newName, String parentPin) throws WalletException {
        parent.verifyPin(parentPin);   // a wrong PIN counts towards locking, as at login
        Student child = store.getChildOf(parent, childId);
        String clean = Validator.validateName(newName);
        if (clean.equals(child.getName())) {
            throw new InvalidInputException("That is already " + clean + "'s name.");
        }
        String oldName = child.getName();
        child.setName(clean);
        notifier.notify(childId, NotificationType.ACCOUNT_UPDATED,
                parent.getName() + " changed your name from " + oldName + " to " + clean + ".");
    }

    /**
     * Removes a child's account. In order:
     *  1. check the parent's PIN and that it is their child
     *  2. return the child's whole balance to the parent (recorded as CHILD_REMOVED; nothing changes if it fails)
     *  3. close the child's pending money requests
     *  4. unlink the child and delete the account (the mobile number can be used again)
     * The ledger is NOT changed: old entries stay and show the name as "Name (removed)".
     *
     * @return the amount returned to the parent, in paise
     * @throws exception.WalletLimitExceededException if the parent's wallet cannot take the child's balance
     */
    public long removeChild(Parent parent, String childId, String parentPin) throws WalletException {
        parent.verifyPin(parentPin);
        Student child = store.getChildOf(parent, childId);
        long returned = transactions.returnBalanceToParent(parent, child);   // step 2 throws before anything else
        for (MoneyRequest r : store.getRequests()) {
            if (r.getStudentId().equals(childId) && r.getStatus() == RequestStatus.PENDING) {
                closeRequest(r);
            }
        }
        parent.removeChild(childId);
        store.removeUser(childId);
        notifier.notify(parent.getUserId(), NotificationType.ACCOUNT_UPDATED, child.getName()
                + "'s account was removed. " + MoneyUtil.format(returned) + " was returned to your wallet.");
        return returned;
    }

    private static void closeRequest(MoneyRequest r) {
        try {
            r.reject("Closed: the student's account was removed");
        } catch (InvalidRequestStateException impossible) {
            throw new IllegalStateException(impossible);   // only PENDING requests reach here
        }
    }
}
