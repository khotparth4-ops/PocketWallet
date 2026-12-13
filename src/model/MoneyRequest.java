package model;

import exception.InvalidRequestStateException;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * A student's request for money. It starts PENDING and is resolved ONCE, to APPROVED or REJECTED.
 * The status can only change through approve()/reject(), which refuse to work twice.
 */
public class MoneyRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String requestId;
    private final String studentId;
    private final String parentId;
    private final long amountPaise;
    private final Category category;
    private final String reason;
    private final LocalDateTime createdAt;
    private RequestStatus status = RequestStatus.PENDING;
    private LocalDateTime resolvedAt;   // null while PENDING
    private String parentRemark;        // reason for rejection; null otherwise
    private boolean capRaised;          // true once the parent used this approval to raise a cap

    /** Creates a PENDING request stamped with the current time. Inputs must already be validated. */
    public MoneyRequest(String requestId, String studentId, String parentId,
                        long amountPaise, Category category, String reason) {
        this.requestId = requestId;
        this.studentId = studentId;
        this.parentId = parentId;
        this.amountPaise = amountPaise;
        this.category = category;
        this.reason = reason;
        this.createdAt = LocalDateTime.now();
    }

    /**
     * Marks the request APPROVED. Called only after the money transfer succeeded.
     *
     * @throws InvalidRequestStateException if it was already approved or rejected
     */
    public void approve() throws InvalidRequestStateException {
        approve(null);
    }

    /**
     * Marks the request APPROVED with an optional parent remark.
     *
     * @throws InvalidRequestStateException if it was already approved or rejected
     */
    public void approve(String remark) throws InvalidRequestStateException {
        requirePending();
        status = RequestStatus.APPROVED;
        parentRemark = (remark == null || remark.isBlank()) ? null : remark;
        resolvedAt = LocalDateTime.now();
    }

    /**
     * Marks the request REJECTED with the parent's remark.
     *
     * @throws InvalidRequestStateException if it was already approved or rejected
     */
    public void reject(String remark) throws InvalidRequestStateException {
        requirePending();
        status = RequestStatus.REJECTED;
        parentRemark = remark;
        resolvedAt = LocalDateTime.now();
    }

    /**
     * Records that this approved request was used to raise a cap, so it cannot be used twice.
     *
     * @throws InvalidRequestStateException if the request is not APPROVED or the cap was already raised
     */
    public void markCapRaised() throws InvalidRequestStateException {
        if (status != RequestStatus.APPROVED) {
            throw new InvalidRequestStateException("Only an approved request can raise a cap.");
        }
        if (capRaised) {
            throw new InvalidRequestStateException("The cap was already raised for request " + requestId + ".");
        }
        capRaised = true;
    }

    /** @return true if this request was already used to raise a cap */
    public boolean isCapRaised() {
        return capRaised;
    }

    /** @throws InvalidRequestStateException unless the request is still PENDING */
    public void requirePending() throws InvalidRequestStateException {
        if (status != RequestStatus.PENDING) {
            throw new InvalidRequestStateException("Request " + requestId + " is already " + status + ".");
        }
    }

    /** @return the ID, e.g. REQ0001 */
    public String getRequestId() {
        return requestId;
    }

    /** @return the requesting student's user ID */
    public String getStudentId() {
        return studentId;
    }

    /** @return the parent's user ID */
    public String getParentId() {
        return parentId;
    }

    /** @return the amount asked for, in paise */
    public long getAmountPaise() {
        return amountPaise;
    }

    /** @return the category the money is for */
    public Category getCategory() {
        return category;
    }

    /** @return the student's reason */
    public String getReason() {
        return reason;
    }

    /** @return PENDING, APPROVED or REJECTED */
    public RequestStatus getStatus() {
        return status;
    }

    /** @return when the student created it */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /** @return when it was approved/rejected, or null while PENDING */
    public LocalDateTime getResolvedAt() {
        return resolvedAt;
    }

    /** @return the parent's rejection remark, or null */
    public String getParentRemark() {
        return parentRemark;
    }
}
