package model;

/** Outcome of a transaction. Failed and rolled-back attempts are recorded too, so the ledger is a full audit trail. */
public enum TransactionStatus {
    SUCCESS,      // money moved
    FAILED,       // rejected before any money moved (e.g. cap exceeded)
    ROLLED_BACK   // money left one wallet, the next step failed, and it was put back
}
