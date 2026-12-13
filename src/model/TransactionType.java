package model;

/** What kind of money movement a ledger entry records. */
public enum TransactionType {
    ADD_MONEY,          // simulated bank -> parent wallet
    TRANSFER_TO_CHILD,  // parent wallet -> child wallet (pocket money)
    SPEND,              // student wallet -> merchant
    REQUEST_PAYOUT,     // parent -> child, because the parent approved a money request
    CHILD_REMOVED,      // child -> parent: the balance returned when a parent removes a child's account
    WALLET_TRANSFER     // student wallet -> another PocketWallet user (by mobile number)
}
