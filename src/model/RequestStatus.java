package model;

/** Life cycle of a money request. Only a PENDING request can be approved or rejected. */
public enum RequestStatus {
    PENDING, APPROVED, REJECTED
}
