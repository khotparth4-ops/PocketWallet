package config;

/**
 * Every limit the app enforces, kept in ONE place so a rule is changed in exactly one line.
 *
 * SIMULATED values, loosely inspired by RBI prepaid-wallet (PPI) and NPCI UPI rules.
 * They are NOT legally accurate.
 *
 * Money values are in paise (Rs 1 = 100 paise); see util.MoneyUtil for why.
 */
public final class Limits {

    /** Private constructor: this class only holds constants, so nobody should create an object of it. */
    private Limits() { }

    // Multiplying by this lets the values below be read as rupees while being stored as paise.
    private static final long RUPEE = 100;

    // ----- money limits (paise) -----
    public static final long MAX_ADD_MONEY_PER_TXN = 50_000 * RUPEE;          // parent: bank -> wallet
    public static final long MAX_WALLET_BALANCE = 2_00_000 * RUPEE;           // any wallet (Rs 2 lakh)
    public static final long MAX_TRANSFER_TO_CHILD_PER_TXN = 15_000 * RUPEE;  // parent -> child
    public static final long MAX_SPEND_PER_TXN = 5_000 * RUPEE;               // student spend
    public static final long MIN_AMOUNT = 1 * RUPEE;                          // smallest allowed payment

    // ----- security -----
    public static final int MAX_PIN_ATTEMPTS = 3;   // wrong PINs in a row before the account locks
    public static final int PIN_LENGTH = 4;
    public static final int PARENT_AUTO_UNLOCK_MINUTES = 30;  // a locked PARENT unlocks itself after this

    // ----- alerts, reports, family size -----
    public static final int NEAR_LIMIT_PERCENT = 80;
    public static final int MINI_STATEMENT_SIZE = 5;
    public static final int RECENT_ACTIVITY_SIZE = 8;   // desktop app: family activity on the parent's home screen
    public static final int MAX_CHILDREN_PER_PARENT = 5;

    // ----- text input lengths -----
    public static final int MIN_NAME_LENGTH = 2;
    public static final int MAX_NAME_LENGTH = 40;
    public static final int MAX_TEXT_LENGTH = 50;   // merchant name, request reason, parent remark
    public static final int MAX_NOTE_LENGTH = 100;  // a user's private note on a transaction
}
