package service;

import config.Limits;
import exception.InvalidInputException;
import exception.InvalidRequestStateException;
import exception.RequestNotFoundException;
import exception.UnauthorizedActionException;
import exception.WalletException;
import model.Category;
import model.MoneyRequest;
import model.NotificationType;
import model.Parent;
import model.RequestStatus;
import model.Student;
import model.Transaction;
import model.TransactionType;
import util.IdGenerator;
import util.MoneyUtil;
import util.Validator;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Money requests: a student asks, the parent approves (money moves automatically) or rejects.
 * After approving, the parent may also raise that category's cap for the approval month only.
 */
public class RequestService {

    private final DataStore store;
    private final NotificationService notifier;
    private final TransactionService transactions;

    /** @param transactions used to pay out approved requests, reusing the transfer-with-rollback logic */
    public RequestService(DataStore store, NotificationService notifier, TransactionService transactions) {
        this.store = store;
        this.notifier = notifier;
        this.transactions = transactions;
    }

    /**
     * Student asks their parent for money. The parent is notified.
     *
     * @throws WalletException if the amount or reason is invalid (amount limit = one parent-to-child transfer)
     */
    public MoneyRequest createRequest(Student student, long amountPaise, Category category, String reason)
            throws WalletException {
        Validator.checkAmount(amountPaise, Limits.MAX_TRANSFER_TO_CHILD_PER_TXN);
        String cleanReason = Validator.validateText(reason, "Reason");
        MoneyRequest request = new MoneyRequest(store.nextId(IdGenerator.REQUEST), student.getUserId(),
                student.getParentId(), amountPaise, category, cleanReason);
        store.addRequest(request);
        notifier.notify(student.getParentId(), NotificationType.REQUEST_RECEIVED, student.getName() + " requests "
                + MoneyUtil.format(amountPaise) + " for " + category + ": " + cleanReason
                + " (" + request.getRequestId() + ")");
        return request;
    }

    /** @return this parent's PENDING requests, oldest first */
    public List<MoneyRequest> getPendingRequests(Parent parent) {
        List<MoneyRequest> pending = new ArrayList<>();
        for (MoneyRequest r : store.getRequests()) {
            if (r.getParentId().equals(parent.getUserId()) && r.getStatus() == RequestStatus.PENDING) {
                pending.add(r);
            }
        }
        return pending;
    }

    /** @return this parent's APPROVED and REJECTED requests, the most recently decided first */
    public List<MoneyRequest> getResolvedRequests(Parent parent) {
        List<MoneyRequest> resolved = new ArrayList<>();
        for (MoneyRequest r : store.getRequests()) {
            if (r.getParentId().equals(parent.getUserId()) && r.getStatus() != RequestStatus.PENDING) {
                resolved.add(r);
            }
        }
        // Comparator.comparing builds "compare by resolvedAt"; reversed() makes it newest first.
        resolved.sort(Comparator.comparing(MoneyRequest::getResolvedAt).reversed());
        return resolved;
    }

    /** @return all of this student's requests (any status), newest first */
    public List<MoneyRequest> getRequestsOf(Student student) {
        List<MoneyRequest> mine = new ArrayList<>();
        for (MoneyRequest r : store.getRequests()) {
            if (r.getStudentId().equals(student.getUserId())) {
                mine.add(0, r);   // insert at the front: store order is oldest first, we want newest first
            }
        }
        return mine;
    }

    /**
     * Approves a request: transfers the money, and ONLY if that succeeds marks it APPROVED.
     * If the transfer fails (e.g. parent balance too low) the request stays PENDING.
     *
     * @return the REQUEST_PAYOUT transaction
     */
    public Transaction approve(Parent parent, String requestId) throws WalletException {
        return approve(parent, requestId, null);
    }

    /**
     * Approves a request with an optional parent remark: transfers the money, and ONLY if that succeeds
     * marks it APPROVED. If the transfer fails (e.g. parent balance too low) the request stays PENDING.
     *
     * @return the REQUEST_PAYOUT transaction
     */
    public Transaction approve(Parent parent, String requestId, String remark) throws WalletException {
        String cleanRemark = null;
        if (remark != null && !remark.isBlank()) {
            cleanRemark = Validator.validateText(remark, "Remark");
        }
        MoneyRequest request = findOwnRequest(parent, requestId);
        request.requirePending();
        Transaction payout = transactions.transfer(parent, request.getStudentId(), request.getAmountPaise(),
                "Request " + requestId, TransactionType.REQUEST_PAYOUT, request.getCategory());
        request.approve(cleanRemark);
        String msg = "Your request " + requestId + " for " + MoneyUtil.format(request.getAmountPaise())
                + " was approved. Money added."
                + (cleanRemark == null ? "" : " Note: " + cleanRemark);
        notifier.notify(request.getStudentId(), NotificationType.REQUEST_APPROVED, msg);
        return payout;
    }

    /**
     * Rejects a request with the parent's remark. No money moves. The student is notified.
     */
    public void reject(Parent parent, String requestId, String remark) throws WalletException {
        String cleanRemark = Validator.validateText(remark, "Remark");
        MoneyRequest request = findOwnRequest(parent, requestId);
        request.reject(cleanRemark);
        notifier.notify(request.getStudentId(), NotificationType.REQUEST_REJECTED, "Your request "
                + requestId + " was rejected: " + cleanRemark);
    }

    /**
     * After approving, the parent may raise the request's category cap by the request amount,
     * for the month of approval ONLY. Next month the normal cap applies again automatically.
     *
     * @throws InvalidInputException        if that category has no cap (nothing to raise)
     * @throws InvalidRequestStateException if the request is not approved or was already used for a raise
     */
    public void raiseCapForApprovedRequest(Parent parent, String requestId) throws WalletException {
        MoneyRequest request = findOwnRequest(parent, requestId);
        Student child = store.getChildOf(parent, request.getStudentId());
        if (child.getCap(request.getCategory()) == null) {
            throw new InvalidInputException("No " + request.getCategory() + " cap is set, so there is nothing to raise.");
        }
        request.markCapRaised();   // checks APPROVED and not-already-raised before anything changes
        YearMonth month = YearMonth.from(request.getResolvedAt());
        child.addCapIncrease(request.getCategory(), month, request.getAmountPaise());
    }

    // Finds a request and checks it belongs to this parent's family.
    private MoneyRequest findOwnRequest(Parent parent, String requestId)
            throws RequestNotFoundException, UnauthorizedActionException {
        MoneyRequest request = store.getRequest(requestId == null ? "" : requestId.trim().toUpperCase());
        if (request == null) {
            throw new RequestNotFoundException("No request found with ID " + requestId + ".");
        }
        if (!request.getParentId().equals(parent.getUserId())) {
            throw new UnauthorizedActionException("That request is not from one of your children.");
        }
        return request;
    }
}
