package model;

import config.Limits;
import exception.AccountLockedException;
import exception.InvalidInputException;
import exception.InvalidPinException;
import util.Validator;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Common base for Parent and Student.
 *
 * ABSTRACT class because a plain "User" never exists in the app, only a Parent or a Student,
 * and because both share real fields and code (PIN, lock, inbox, wallet). An interface could not
 * hold these fields; an abstract class can, and can still force subclasses to write getRole().
 */
public abstract class User implements Serializable, Notifiable {

    private static final long serialVersionUID = 1L;

    private final String userId;
    private String name;              // not final: a parent can rename a child (FamilyService)
    private final String mobile;      // login ID, unique across all users (checked by AuthService)
    private String pinHash;           // we never store the PIN itself, only a salted hash of it
    private String pinSalt;           // random per user; null in save files from before salting
    private int failedAttempts;       // wrong PINs in a row
    private boolean locked;
    private LocalDateTime lockedAt;   // when it locked; null while unlocked
    private final List<Notification> inbox = new ArrayList<>();
    private final Wallet wallet;
    // This user's PRIVATE notes on transactions: txnId -> note text. Kept inside the user, so another user
    // can never see them (privacy by design). Not final: save files from older versions have no map (null).
    private Map<String, String> privateNotes = new HashMap<>();

    /** Creates a user. Name, mobile and PIN must already be validated (AuthService does this). */
    protected User(String userId, String name, String mobile, String pin, Wallet wallet) {
        this.userId = userId;
        this.name = name;
        this.mobile = mobile;
        this.wallet = wallet;
        setPin(pin);
    }

    /** @return "PARENT" or "STUDENT"; each subclass gives its own answer (polymorphism) */
    public abstract String getRole();

    /**
     * Checks a PIN at the current time. See verifyPin(String, LocalDateTime).
     */
    public void verifyPin(String pin) throws InvalidPinException, AccountLockedException {
        verifyPin(pin, LocalDateTime.now());
    }

    /**
     * Checks a PIN. A correct PIN resets the wrong-attempt counter; the 3rd wrong PIN in a row locks the account.
     * Taking "now" as a parameter lets tests pretend 30 minutes have passed without waiting.
     *
     * @throws AccountLockedException if the account is (or just became) locked
     * @throws InvalidPinException    if the PIN is wrong but attempts remain
     */
    public void verifyPin(String pin, LocalDateTime now) throws InvalidPinException, AccountLockedException {
        if (locked && canAutoUnlock()
                && !now.isBefore(lockedAt.plusMinutes(Limits.PARENT_AUTO_UNLOCK_MINUTES))) {
            unlock();   // lock time is over: start again with a clean attempt counter
        }
        if (locked) {
            throw new AccountLockedException("Account is locked after too many wrong PINs. " + unlockHint());
        }
        if (pin != null && pinMatches(pin)) {
            failedAttempts = 0;
            if (pinSalt == null) {
                setPin(pin);   // old save file: upgrade to the salted hash now that we know the PIN
            }
            return;
        }
        failedAttempts++;
        if (failedAttempts >= Limits.MAX_PIN_ATTEMPTS) {
            locked = true;
            lockedAt = now;
            throw new AccountLockedException("Wrong PIN " + Limits.MAX_PIN_ATTEMPTS
                    + " times. Account is now locked. " + unlockHint());
        }
        int left = Limits.MAX_PIN_ATTEMPTS - failedAttempts;
        throw new InvalidPinException("Wrong PIN. " + left + " attempt(s) left before the account locks.");
    }

    /**
     * Changes the PIN after checking the old one.
     *
     * @throws InvalidInputException if the new PIN breaks the PIN rules or equals the old PIN
     */
    public void changePin(String oldPin, String newPin)
            throws InvalidPinException, AccountLockedException, InvalidInputException {
        verifyPin(oldPin);   // a wrong old PIN counts as a failed attempt, same as at login
        Validator.validatePin(newPin);
        if (pinMatches(newPin)) {
            throw new InvalidInputException("New PIN must be different from the old PIN.");
        }
        setPin(newPin);
    }

    /** Unlocks the account and clears the wrong-attempt counter (parent unlocking a child, or auto-unlock). */
    public void unlock() {
        locked = false;
        lockedAt = null;
        failedAttempts = 0;
    }

    /**
     * Whether this kind of user unlocks automatically after Limits.PARENT_AUTO_UNLOCK_MINUTES.
     * Default false; Parent overrides it to true (POLYMORPHISM: same call, different answer per subclass).
     * Students stay locked until their parent unlocks them.
     */
    protected boolean canAutoUnlock() {
        return false;
    }

    // Tells the user how to get back in; depends on the subclass's canAutoUnlock() answer.
    private String unlockHint() {
        if (canAutoUnlock()) {
            return "It unlocks automatically " + Limits.PARENT_AUTO_UNLOCK_MINUTES + " minutes after locking.";
        }
        return "Ask your parent to unlock it.";
    }

    // ----- PIN hashing -----
    // PBKDF2 = a deliberately SLOW hash with a random SALT per user (both from the Java standard library).
    // Salt: two users with the same PIN get different hashes. Slow: guessing all 10,000 PINs from a
    // stolen save file takes minutes per user instead of a split second. A 4-digit PIN can never be
    // fully safe offline; the lock after 3 wrong PINs is what protects the app itself.

    private static final int PIN_HASH_ROUNDS = 60_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private void setPin(String pin) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        pinSalt = Base64.getEncoder().encodeToString(salt);
        pinHash = hashPin(pin, pinSalt);
    }

    private boolean pinMatches(String pin) {
        if (pinSalt == null) {
            // Save file from before salting: the old format was String.hashCode().
            return String.valueOf(pin.hashCode()).equals(pinHash);
        }
        // isEqual takes the same time wherever the first difference is, so timing reveals nothing.
        return MessageDigest.isEqual(hashPin(pin, pinSalt).getBytes(StandardCharsets.UTF_8),
                pinHash.getBytes(StandardCharsets.UTF_8));
    }

    private static String hashPin(String pin, String salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), Base64.getDecoder().decode(salt), PIN_HASH_ROUNDS, 256);
            byte[] hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return Base64.getEncoder().encodeToString(hash);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 is missing from this Java installation", e);   // every JDK 8+ has it
        }
    }

    /** @return true if the PIN is still stored in the old unsalted format (until the next correct login) */
    public boolean usesOldPinFormat() {
        return pinSalt == null;
    }

    // ----- Notifiable -----

    /** Adds a notification to this user's inbox. */
    @Override
    public void addNotification(Notification notification) {
        inbox.add(notification);
    }

    /** @return the unseen notifications, oldest first */
    @Override
    public List<Notification> getUnreadNotifications() {
        List<Notification> unread = new ArrayList<>();
        for (Notification n : inbox) {
            if (!n.isRead()) {
                unread.add(n);
            }
        }
        return unread;
    }

    /** Marks every notification in the inbox as seen. */
    @Override
    public void markAllRead() {
        for (Notification n : inbox) {
            n.markRead();
        }
    }

    // ----- getters -----

    /** @return the whole inbox as a read-only list, so outside code cannot add or delete messages */
    public List<Notification> getInbox() {
        return Collections.unmodifiableList(inbox);
    }

    /** @return the user ID */
    public String getUserId() {
        return userId;
    }

    /** @return the display name */
    public String getName() {
        return name;
    }

    /** @return the 10-digit mobile number used to log in */
    public String getMobile() {
        return mobile;
    }

    /** @return true if the account is locked */
    public boolean isLocked() {
        return locked;
    }

    /** @return wrong PINs entered in a row */
    public int getFailedAttempts() {
        return failedAttempts;
    }

    /** @return this user's wallet */
    public Wallet getWallet() {
        return wallet;
    }

    /**
     * Changes the display name. The new name must already be validated (FamilyService does this).
     * The user ID never changes, so the ledger (which stores IDs, not names) shows the new name everywhere.
     */
    public void setName(String newName) {
        this.name = newName;
    }

    /** @return this user's private note on a transaction, or null if they wrote none */
    public String getPrivateNote(String txnId) {
        return notes().get(txnId);
    }

    /** Stores (or, with null, deletes) this user's private note on a transaction. Checked by NoteService first. */
    public void setPrivateNote(String txnId, String note) {
        if (note == null) {
            notes().remove(txnId);
        } else {
            notes().put(txnId, note);
        }
    }

    // Older save files were written before notes existed, so the map can be null after loading.
    private Map<String, String> notes() {
        if (privateNotes == null) {
            privateNotes = new HashMap<>();
        }
        return privateNotes;
    }
}
