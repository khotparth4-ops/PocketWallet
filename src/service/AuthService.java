package service;

import exception.AccountLockedException;
import exception.ChildLimitExceededException;
import exception.DuplicateUserException;
import exception.InvalidAmountException;
import exception.InvalidInputException;
import exception.InvalidPinException;
import exception.UnauthorizedActionException;
import exception.UserNotFoundException;
import model.Category;
import model.NotificationType;
import model.Parent;
import model.Student;
import model.User;
import model.Wallet;
import util.IdGenerator;
import util.Validator;

/**
 * Accounts: registering parents, adding children, login, PIN lock/unlock, PIN change,
 * and the per-child settings a parent controls (category caps, low-balance alert).
 */
public class AuthService {

    private final DataStore store;
    private final NotificationService notifier;

    /** @param store where users live; @param notifier used to report account locks */
    public AuthService(DataStore store, NotificationService notifier) {
        this.store = store;
        this.notifier = notifier;
    }

    /**
     * Creates a parent account with an empty wallet.
     *
     * @throws InvalidInputException  if the name, mobile or PIN breaks a rule
     * @throws DuplicateUserException if the mobile is already registered
     */
    public Parent registerParent(String name, String mobile, String pin)
            throws InvalidInputException, DuplicateUserException {
        String cleanName = Validator.validateName(name);
        String cleanMobile = checkNewMobile(mobile);
        Validator.validatePin(pin);
        String userId = store.nextId(IdGenerator.USER);
        Parent parent = new Parent(userId, cleanName, cleanMobile, pin, newWallet(userId));
        store.addUser(parent);
        return parent;
    }

    /**
     * Parent creates a child's account (students cannot sign up on their own).
     *
     * @throws ChildLimitExceededException if the parent already has the maximum number of children
     */
    public Student addChild(Parent parent, String name, String mobile, String initialPin)
            throws InvalidInputException, DuplicateUserException, ChildLimitExceededException {
        String cleanName = Validator.validateName(name);
        String cleanMobile = checkNewMobile(mobile);
        Validator.validatePin(initialPin);
        String userId = store.nextId(IdGenerator.USER);
        Student child = new Student(userId, cleanName, cleanMobile, initialPin, newWallet(userId), parent.getUserId());
        parent.addChild(userId);   // throws if the family is full, BEFORE the child is stored
        store.addUser(child);
        return child;
    }

    /**
     * Logs in with mobile + PIN.
     *
     * @return the logged-in Parent or Student (the menus check getRole() to show the right menu)
     * @throws UserNotFoundException  if no account uses this mobile
     * @throws InvalidPinException    if the PIN is wrong
     * @throws AccountLockedException if the account is locked (or this attempt locked it)
     */
    public User login(String mobile, String pin)
            throws UserNotFoundException, InvalidPinException, AccountLockedException {
        User user = store.findByMobile(mobile == null ? "" : mobile.trim());
        if (user == null) {
            throw new UserNotFoundException("No account found for that mobile number.");
        }
        boolean wasLocked = user.isLocked();
        try {
            user.verifyPin(pin);
        } catch (AccountLockedException e) {
            notifyIfJustLocked(user, wasLocked);
            throw e;   // re-throw so the menu still shows the message
        }
        return user;
    }

    /**
     * Changes a logged-in user's PIN. A wrong old PIN counts towards locking, as at login.
     */
    public void changePin(User user, String oldPin, String newPin)
            throws InvalidPinException, AccountLockedException, InvalidInputException {
        boolean wasLocked = user.isLocked();
        try {
            user.changePin(oldPin, newPin);
        } catch (AccountLockedException e) {
            notifyIfJustLocked(user, wasLocked);
            throw e;
        }
    }

    /**
     * Verifies a logged-in user's 4-digit PIN before authorizing a payment or transfer.
     * Uses the same 3-attempt lockout and parent-notification rules as login.
     */
    public void verifyTransactionPin(User user, String pin)
            throws InvalidPinException, AccountLockedException {
        boolean wasLocked = user.isLocked();
        try {
            user.verifyPin(pin);
        } catch (AccountLockedException e) {
            notifyIfJustLocked(user, wasLocked);
            throw e;
        }
    }

    /**
     * Parent unlocks their own child's locked account.
     *
     * @throws UnauthorizedActionException if it is not this parent's child
     * @throws InvalidInputException       if the account is not locked
     */
    public void unlockChild(Parent parent, String childId) throws UnauthorizedActionException, InvalidInputException {
        Student child = store.getChildOf(parent, childId);
        if (!child.isLocked()) {
            throw new InvalidInputException(child.getName() + "'s account is not locked.");
        }
        child.unlock();
        notifier.notify(childId, NotificationType.ACCOUNT_UPDATED,
                "Your account was unlocked by " + parent.getName() + ".");
    }

    /**
     * Parent sets a default monthly pocket-money allowance for a child (0 = off).
     */
    public void setMonthlyAllowance(Parent parent, String childId, long allowancePaise)
            throws UnauthorizedActionException, InvalidAmountException, exception.TransactionLimitExceededException {
        Student child = store.getChildOf(parent, childId);
        if (allowancePaise != 0) {
            Validator.checkAmount(allowancePaise, config.Limits.MAX_TRANSFER_TO_CHILD_PER_TXN);
        }
        child.setMonthlyAllowancePaise(allowancePaise);
    }

    /**
     * Parent sets a child's monthly cap for one category (0 = no spending allowed in it).
     */
    public void setCategoryCap(Parent parent, String childId, Category category, long capPaise)
            throws UnauthorizedActionException, InvalidAmountException {
        Student child = store.getChildOf(parent, childId);
        Validator.checkCapOrThreshold(capPaise);
        child.setCap(category, capPaise);
    }

    /**
     * Parent removes a child's monthly cap for one category so spending is uncapped again.
     */
    public void clearCategoryCap(Parent parent, String childId, Category category)
            throws UnauthorizedActionException {
        Student child = store.getChildOf(parent, childId);
        child.clearCap(category);
    }

    /**
     * Parent sets the balance below which they get a LOW_BALANCE alert (0 = off).
     * Setting it re-arms the alert, so the next drop below the new level is reported.
     */
    public void setLowBalanceThreshold(Parent parent, String childId, long thresholdPaise)
            throws UnauthorizedActionException, InvalidAmountException {
        Student child = store.getChildOf(parent, childId);
        Validator.checkCapOrThreshold(thresholdPaise);
        child.setLowBalanceThreshold(thresholdPaise);
        child.setLowBalanceAlertSent(false);
    }

    // ----- helpers -----

    // Validates the mobile format and makes sure nobody uses it yet.
    private String checkNewMobile(String mobile) throws InvalidInputException, DuplicateUserException {
        String cleanMobile = Validator.validateMobile(mobile);
        if (store.isMobileTaken(cleanMobile)) {
            throw new DuplicateUserException("Mobile " + cleanMobile + " is already registered.");
        }
        return cleanMobile;
    }

    private Wallet newWallet(String ownerId) {
        return new Wallet(store.nextId(IdGenerator.WALLET), ownerId);
    }

    // Sends the lock alerts only on the attempt that CAUSED the lock, not on every later try.
    private void notifyIfJustLocked(User user, boolean wasLocked) {
        if (wasLocked || !user.isLocked()) {
            return;
        }
        notifier.notify(user.getUserId(), NotificationType.ACCOUNT_LOCKED,
                "Your account was locked after too many wrong PINs.");
        if (user instanceof Student) {
            Student child = (Student) user;
            notifier.notify(child.getParentId(), NotificationType.ACCOUNT_LOCKED,
                    child.getName() + "'s account was locked after too many wrong PINs. "
                            + "You can unlock it from your menu.");
        }
    }
}
