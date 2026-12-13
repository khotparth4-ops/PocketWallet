package model;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * One entry in the ledger. Every attempt is recorded, including FAILED and ROLLED_BACK ones,
 * so the history is a complete audit trail.
 *
 * IMMUTABLE: every field is final and there are no setters. The service decides the final
 * status before creating the object, so a recorded transaction can never be edited afterwards.
 */
public class Transaction implements Serializable {

    private static final long serialVersionUID = 1L;

    /** The "from" value for ADD_MONEY: money comes from the simulated bank, not from a user. */
    public static final String BANK = "BANK";

    private final String txnId;
    private final TransactionType type;
    private final String fromUserId;    // BANK for ADD_MONEY
    private final String toUserId;      // for SPEND this is the merchant name
    private final long amountPaise;
    private final Category category;    // null unless SPEND or REQUEST_PAYOUT
    private final TransactionStatus status;
    private final String note;          // reason, merchant, or why it failed
    private final LocalDateTime timestamp;

    /** Creates a transaction stamped with the current time. */
    public Transaction(String txnId, TransactionType type, String fromUserId, String toUserId,
                       long amountPaise, Category category, TransactionStatus status, String note) {
        this(txnId, type, fromUserId, toUserId, amountPaise, category, status, note, LocalDateTime.now());
    }

    /**
     * Same, with an explicit time. Used ONLY by DemoDataLoader and the tests, to create
     * back-dated history such as last month's spending.
     */
    public Transaction(String txnId, TransactionType type, String fromUserId, String toUserId,
                       long amountPaise, Category category, TransactionStatus status, String note,
                       LocalDateTime timestamp) {
        this.txnId = txnId;
        this.type = type;
        this.fromUserId = fromUserId;
        this.toUserId = toUserId;
        this.amountPaise = amountPaise;
        this.category = category;
        this.status = status;
        this.note = note;
        this.timestamp = timestamp;
    }

    /** @return the ID, e.g. TXN0001 */
    public String getTxnId() {
        return txnId;
    }

    /** @return what kind of money movement this was */
    public TransactionType getType() {
        return type;
    }

    /** @return the payer's user ID, or BANK */
    public String getFromUserId() {
        return fromUserId;
    }

    /** @return the receiver's user ID, or the merchant name for a SPEND */
    public String getToUserId() {
        return toUserId;
    }

    /** @return the amount in paise */
    public long getAmountPaise() {
        return amountPaise;
    }

    /** @return the category, or null for ADD_MONEY and TRANSFER_TO_CHILD */
    public Category getCategory() {
        return category;
    }

    /** @return SUCCESS, FAILED or ROLLED_BACK */
    public TransactionStatus getStatus() {
        return status;
    }

    /** @return the note (reason, merchant or failure reason) */
    public String getNote() {
        return note;
    }

    /** @return when it happened */
    public LocalDateTime getTimestamp() {
        return timestamp;
    }
}
