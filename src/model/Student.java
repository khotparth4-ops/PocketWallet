package model;

import java.time.YearMonth;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * A student: spends pocket money in categories, within monthly caps set by the parent.
 * INHERITANCE: gets PIN, lock, inbox and wallet from User; adds caps and alert settings.
 *
 * This class only STORES the settings. The money rules (blocking a spend, sending alerts)
 * live in TransactionService.
 */
public class Student extends User {

    private static final long serialVersionUID = 1L;

    private final String parentId;

    // EnumMap: keys are enum values, stored internally as a small array, so it is fast and
    // always iterates in enum order (TRAVEL, FOOD, MISC). A missing key means "cap not set yet".
    private final EnumMap<Category, Long> monthlyCategoryCaps = new EnumMap<>(Category.class);

    // One-month cap raises the parent gave when approving a request.
    // Key = monthKey(...), e.g. "FOOD-2026-12" -> extra paise for December 2026 only.
    // Because the month is part of the key, January simply finds no entry: nothing to reset.
    private final Map<String, Long> monthlyCapIncreases = new HashMap<>();

    private long lowBalanceThreshold;      // 0 = low-balance alert switched off
    private boolean lowBalanceAlertSent;   // stops repeat alerts until the balance recovers

    // Category alerts already sent, e.g. "FOOD-2026-12-80". Same month-in-the-key idea as above.
    private final Set<String> alertsSent = new HashSet<>();

    // Default monthly pocket money allowance (0 = not configured) and last month it was paid.
    private long monthlyAllowancePaise;
    private YearMonth lastAllowancePaidMonth;

    /** Creates a student linked to a parent. Inputs must already be validated (AuthService does this). */
    public Student(String userId, String name, String mobile, String pin, Wallet wallet, String parentId) {
        super(userId, name, mobile, pin, wallet);
        this.parentId = parentId;
    }

    /** @return "STUDENT" */
    @Override
    public String getRole() {
        return "STUDENT";
    }

    /** Builds the key used for month-specific data, e.g. monthKey(FOOD, 2026-12) gives "FOOD-2026-12". */
    public static String monthKey(Category category, YearMonth month) {
        return category + "-" + month;
    }

    /** Sets the monthly cap for a category. 0 means no spending allowed in that category. */
    public void setCap(Category category, long capPaise) {
        monthlyCategoryCaps.put(category, capPaise);
    }

    /** Removes the monthly cap for a category so spending is uncapped again. */
    public void clearCap(Category category) {
        monthlyCategoryCaps.remove(category);
    }

    /** @return the base monthly cap in paise, or null if the parent has not set one (then spending is not capped) */
    public Long getCap(Category category) {
        return monthlyCategoryCaps.get(category);
    }

    /** Raises one category's cap for ONE month only. Several raises in the same month add up. */
    public void addCapIncrease(Category category, YearMonth month, long extraPaise) {
        String key = monthKey(category, month);
        monthlyCapIncreases.put(key, getCapIncrease(category, month) + extraPaise);
    }

    /** @return the one-month raise for that category and month, 0 if none */
    public long getCapIncrease(Category category, YearMonth month) {
        return monthlyCapIncreases.getOrDefault(monthKey(category, month), 0L);
    }

    /** @return base cap + that month's raise, or null if no base cap is set */
    public Long getEffectiveCap(Category category, YearMonth month) {
        Long base = getCap(category);
        if (base == null) {
            return null;
        }
        return base + getCapIncrease(category, month);
    }

    /** @return true if this alert key (e.g. "FOOD-2026-12-80") was already sent */
    public boolean wasAlerted(String alertKey) {
        return alertsSent.contains(alertKey);
    }

    /** Remembers that an alert was sent so it is not sent again. */
    public void markAlerted(String alertKey) {
        alertsSent.add(alertKey);
    }

    /** @return the parent's user ID */
    public String getParentId() {
        return parentId;
    }

    /** @return the low-balance alert level in paise (0 = off) */
    public long getLowBalanceThreshold() {
        return lowBalanceThreshold;
    }

    /** Sets the low-balance alert level in paise (0 = off). Must be validated first. */
    public void setLowBalanceThreshold(long thresholdPaise) {
        this.lowBalanceThreshold = thresholdPaise;
    }

    /** @return true if a low-balance alert was sent and the balance has not recovered since */
    public boolean isLowBalanceAlertSent() {
        return lowBalanceAlertSent;
    }

    /** Records whether the low-balance alert is currently "used up". */
    public void setLowBalanceAlertSent(boolean sent) {
        this.lowBalanceAlertSent = sent;
    }

    /** @return configured monthly pocket-money allowance in paise (0 = not set) */
    public long getMonthlyAllowancePaise() {
        return monthlyAllowancePaise;
    }

    /** Sets the default monthly pocket-money allowance in paise (0 = off). */
    public void setMonthlyAllowancePaise(long monthlyAllowancePaise) {
        this.monthlyAllowancePaise = monthlyAllowancePaise;
    }

    /** @return the last month the recurring monthly allowance was paid, or null if never paid */
    public YearMonth getLastAllowancePaidMonth() {
        return lastAllowancePaidMonth;
    }

    /** Records the month in which the monthly allowance was paid. */
    public void setLastAllowancePaidMonth(YearMonth month) {
        this.lastAllowancePaidMonth = month;
    }

    /** @return true if a positive monthly allowance is configured and has not yet been paid in the given month */
    public boolean isAllowanceDueFor(YearMonth month) {
        return monthlyAllowancePaise > 0 && !month.equals(lastAllowancePaidMonth);
    }
}
