package service;

import exception.UnauthorizedActionException;
import exception.InvalidInputException;
import model.Category;
import model.MoneyRequest;
import model.Parent;
import model.SavingsGoal;
import model.Student;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import model.User;
import util.IdGenerator;

import java.io.Serializable;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Holds ALL the app's data in collections. It is Serializable, so saving this ONE object to a file
 * saves everything it points to (users, wallets, inboxes, ledger, requests, ID counters).
 * Services hold the business rules; this class only stores and looks things up.
 */
public class DataStore implements Serializable {

    private static final long serialVersionUID = 1L;

    // userId -> User. A Map gives instant lookup by ID; LinkedHashMap also remembers the order users were added.
    private final Map<String, User> usersById = new LinkedHashMap<>();

    // mobile -> userId. Makes login lookup instant and makes "is this mobile taken?" a one-line check.
    private final Map<String, String> userIdByMobile = new HashMap<>();

    // Every transaction ever attempted, in the order it happened. A List keeps that order.
    private final List<Transaction> ledger = new ArrayList<>();

    // requestId -> MoneyRequest, in creation order.
    private final Map<String, MoneyRequest> requestsById = new LinkedHashMap<>();

    // userId -> name of a user whose account was REMOVED. The ledger keeps their old entries (history is never
    // deleted), so we still need a name to show for them. Not final: older save files do not have this map.
    private Map<String, String> removedUserNames = new HashMap<>();

    // Saved together with the data, so IDs keep counting up after a restart.
    private final IdGenerator idGenerator = new IdGenerator();

    // Custom family-scoped categories & transaction category overrides (nullable for older save files).
    private Map<String, List<String>> customCategoriesByFamily = new HashMap<>();
    private Map<String, String> customCategoryByTxnId = new HashMap<>();

    // Student savings jars / wishlist goals (nullable for older save files).
    private Map<String, List<SavingsGoal>> savingsGoalsByStudent = new HashMap<>();

    /** @return the next ID for a prefix from IdGenerator, e.g. nextId(IdGenerator.TRANSACTION) gives TXN0001 */
    public String nextId(String prefix) {
        return idGenerator.next(prefix);
    }

    // ----- users -----

    /** Stores a new user and indexes their mobile number. */
    public void addUser(User user) {
        usersById.put(user.getUserId(), user);
        userIdByMobile.put(user.getMobile(), user.getUserId());
    }

    /**
     * Deletes a user's account (used by FamilyService.removeChild). The mobile number becomes free again.
     * Their ledger entries stay; displayName() shows them as "Name (removed)".
     */
    public void removeUser(String userId) {
        User user = usersById.remove(userId);
        if (user != null) {
            userIdByMobile.remove(user.getMobile());
            removedNames().put(userId, user.getName());
        }
    }

    /** @return a user's name for screens and receipts; works for removed users too, e.g. "Aarav (removed)" */
    public String displayName(String userId) {
        User user = usersById.get(userId);
        if (user != null) {
            return user.getName();
        }
        String removed = removedNames().get(userId);
        return removed != null ? removed + " (removed)" : userId;
    }

    // Older save files were written before this map existed, so it can be null after loading.
    private Map<String, String> removedNames() {
        if (removedUserNames == null) {
            removedUserNames = new HashMap<>();
        }
        return removedUserNames;
    }

    /** @return true if some user already uses this mobile number */
    public boolean isMobileTaken(String mobile) {
        return userIdByMobile.containsKey(mobile);
    }

    /** @return the user with this mobile number, or null if none */
    public User findByMobile(String mobile) {
        String userId = userIdByMobile.get(mobile);
        return (userId == null) ? null : usersById.get(userId);
    }

    /** @return the user with this ID, or null if none */
    public User getUser(String userId) {
        return usersById.get(userId);
    }

    /**
     * Returns one of this parent's children.
     *
     * @throws UnauthorizedActionException if the student is not this parent's child (or does not exist)
     */
    public Student getChildOf(Parent parent, String childId) throws UnauthorizedActionException {
        if (!parent.isParentOf(childId)) {
            throw new UnauthorizedActionException("That student is not one of your children.");
        }
        // Safe cast: Parent.addChild is only ever called with a Student's ID.
        return (Student) usersById.get(childId);
    }

    /** @return this parent's children as Student objects, in the order they were added */
    public List<Student> getChildren(Parent parent) {
        List<Student> children = new ArrayList<>();
        for (String childId : parent.getChildIds()) {
            children.add((Student) usersById.get(childId));
        }
        return children;
    }

    // ----- ledger -----

    /** Appends a transaction to the ledger. Nothing is ever removed or edited. */
    public void addTransaction(Transaction transaction) {
        ledger.add(transaction);
    }

    /** @return the transaction with this ID, or null if none */
    public Transaction findTransaction(String txnId) {
        for (Transaction t : ledger) {
            if (t.getTxnId().equals(txnId)) {
                return t;
            }
        }
        return null;
    }

    /** @return the whole ledger as a read-only list, oldest first */
    public List<Transaction> getLedger() {
        return Collections.unmodifiableList(ledger);
    }

    /**
     * Adds up a student's SUCCESSFUL spends in one category during one month, straight from the ledger.
     * Because the month is part of the question, caps "reset" every month with no reset code.
     */
    public long getSpent(String studentId, Category category, YearMonth month) {
        long total = 0;
        for (Transaction t : ledger) {
            boolean isSpend = t.getType() == TransactionType.SPEND
                    || t.getType() == TransactionType.WALLET_TRANSFER;
            boolean match = isSpend
                    && t.getStatus() == TransactionStatus.SUCCESS
                    && studentId.equals(t.getFromUserId())
                    && t.getCategory() == category
                    && YearMonth.from(t.getTimestamp()).equals(month);
            if (match) {
                total += t.getAmountPaise();
            }
        }
        return total;
    }

    // ----- money requests -----

    /** Stores a new money request. */
    public void addRequest(MoneyRequest request) {
        requestsById.put(request.getRequestId(), request);
    }

    /** @return the request with this ID, or null if none */
    public MoneyRequest getRequest(String requestId) {
        return requestsById.get(requestId);
    }

    /** @return all requests (read-only), oldest first */
    public Collection<MoneyRequest> getRequests() {
        return Collections.unmodifiableCollection(requestsById.values());
    }

    // ----- custom categories -----

    private Map<String, List<String>> familyCustomCats() {
        if (customCategoriesByFamily == null) {
            customCategoriesByFamily = new HashMap<>();
        }
        return customCategoriesByFamily;
    }

    private Map<String, String> txnCustomCats() {
        if (customCategoryByTxnId == null) {
            customCategoryByTxnId = new HashMap<>();
        }
        return customCategoryByTxnId;
    }

    private String familyKey(User user) {
        if (user instanceof Student s) {
            return s.getParentId();
        }
        return user.getUserId();
    }

    /** @return custom category names created in this user's family */
    public List<String> getCustomCategories(User user) {
        if (user == null) {
            return Collections.emptyList();
        }
        List<String> list = familyCustomCats().get(familyKey(user));
        return list == null ? Collections.emptyList() : Collections.unmodifiableList(list);
    }

    /** Adds a new family-scoped custom spending category and returns its normalized display label. */
    public String addCustomCategory(User user, String rawName) throws InvalidInputException {
        String cleaned = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
        if (cleaned.length() < 2 || cleaned.length() > 20 || !cleaned.matches("[A-Za-z0-9 &\\-]+")) {
            throw new InvalidInputException("Category name must be 2 to 20 letters, numbers, or spaces.");
        }
        for (Category c : Category.values()) {
            if (c.name().equalsIgnoreCase(cleaned)) {
                throw new InvalidInputException(cleaned + " already exists as a default category.");
            }
        }
        String key = familyKey(user);
        List<String> list = familyCustomCats().computeIfAbsent(key, k -> new ArrayList<>());
        for (String existing : list) {
            if (existing.equalsIgnoreCase(cleaned)) {
                return existing;
            }
        }
        String formatted = Character.toUpperCase(cleaned.charAt(0)) + cleaned.substring(1);
        list.add(formatted);
        return formatted;
    }

    /** Attaches a custom category label to a recorded transaction. */
    public void setCustomCategoryForTxn(String txnId, String customName) {
        if (txnId != null && customName != null && !customName.isBlank()) {
            txnCustomCats().put(txnId, customName.trim());
        }
    }

    /** @return custom category label for this transaction, or null if it uses a built-in category */
    public String getCustomCategoryForTxn(String txnId) {
        return txnId == null ? null : txnCustomCats().get(txnId);
    }

    // ----- savings jars -----

    private Map<String, List<SavingsGoal>> studentGoalsMap() {
        if (savingsGoalsByStudent == null) {
            savingsGoalsByStudent = new HashMap<>();
        }
        return savingsGoalsByStudent;
    }

    /** @return savings jars created by this student (read-only) */
    public List<SavingsGoal> getSavingsGoals(Student student) {
        if (student == null) {
            return Collections.emptyList();
        }
        List<SavingsGoal> list = studentGoalsMap().get(student.getUserId());
        return list == null ? Collections.emptyList() : Collections.unmodifiableList(list);
    }

    /** @return total paise currently earmarked in jars (clamped so it never exceeds wallet balance) */
    public long getTotalSavedInJars(Student student) {
        if (student == null) {
            return 0L;
        }
        long total = 0L;
        for (SavingsGoal g : getSavingsGoals(student)) {
            total += g.getSavedPaise();
        }
        return Math.min(total, student.getWallet().getBalancePaise());
    }

    /** Creates a new savings jar (up to 4 per student). */
    public SavingsGoal createSavingsGoal(Student student, String rawTitle, long targetPaise, String colorKey)
            throws InvalidInputException {
        String title = rawTitle == null ? "" : rawTitle.trim().replaceAll("\\s+", " ");
        if (title.length() < 2 || title.length() > 24) {
            throw new InvalidInputException("Goal name must be 2 to 24 characters.");
        }
        if (targetPaise < 100L) {
            throw new InvalidInputException("Target must be at least \u20B91.00.");
        }
        List<SavingsGoal> list = studentGoalsMap().computeIfAbsent(student.getUserId(), k -> new ArrayList<>());
        if (list.size() >= 4) {
            throw new InvalidInputException("You can have up to 4 active savings jars.");
        }
        String id = nextId("JAR");
        SavingsGoal goal = new SavingsGoal(id, title, targetPaise, colorKey);
        list.add(goal);
        return goal;
    }

    /**
     * Moves money between free wallet balance and a savings jar (or withdraws if amountPaise < 0).
     * Never changes actual Wallet balance; returns actual paise added/withdrawn.
     */
    public long adjustSavingsGoal(Student student, String goalId, long deltaPaise) throws InvalidInputException {
        List<SavingsGoal> list = studentGoalsMap().get(student.getUserId());
        if (list == null) {
            throw new InvalidInputException("Savings jar not found.");
        }
        SavingsGoal target = null;
        for (SavingsGoal g : list) {
            if (g.getGoalId().equals(goalId)) {
                target = g;
                break;
            }
        }
        if (target == null) {
            throw new InvalidInputException("Savings jar not found.");
        }
        if (deltaPaise > 0) {
            long freeInWallet = Math.max(0L, student.getWallet().getBalancePaise() - getTotalSavedInJars(student));
            if (freeInWallet <= 0) {
                throw new InvalidInputException("All wallet funds are already tucked into your jars.");
            }
            long roomLeft = Math.max(0L, target.getTargetPaise() - target.getSavedPaise());
            if (roomLeft <= 0) {
                throw new InvalidInputException(target.getTitle() + " jar is already 100% full!");
            }
            long add = Math.min(deltaPaise, Math.min(freeInWallet, roomLeft));
            target.setSavedPaise(target.getSavedPaise() + add);
            return add;
        } else if (deltaPaise < 0) {
            long sub = Math.min(-deltaPaise, target.getSavedPaise());
            target.setSavedPaise(target.getSavedPaise() - sub);
            return -sub;
        }
        return 0L;
    }

    /** Deletes a savings jar and frees its earmarked amount. */
    public void removeSavingsGoal(Student student, String goalId) {
        List<SavingsGoal> list = studentGoalsMap().get(student.getUserId());
        if (list != null) {
            list.removeIf(g -> g.getGoalId().equals(goalId));
        }
    }
}
