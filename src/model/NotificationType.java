package model;

/** Kinds of in-app inbox messages (simulated: no real SMS or push). */
public enum NotificationType {
    LOW_BALANCE,             // to parent: child's balance fell below the alert level
    CATEGORY_NEAR_LIMIT,     // to parent: child used 80% of a category cap this month
    CATEGORY_LIMIT_REACHED,  // to parent: child used 100% of a category cap this month
    MONEY_RECEIVED,          // to child: parent sent money
    REQUEST_RECEIVED,        // to parent: child asked for money
    REQUEST_APPROVED,        // to child
    REQUEST_REJECTED,        // to child
    ACCOUNT_LOCKED,          // to user (and to parent if a child got locked)
    SPEND_BLOCKED,           // to parent: a child's spend was stopped by a cap
    ACCOUNT_UPDATED          // to parent or child: a child was renamed or removed
}
