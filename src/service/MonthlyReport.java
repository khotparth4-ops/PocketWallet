package service;

import model.Category;
import util.MoneyUtil;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.Locale;

/**
 * One child's spending for one month, per category, built by ReportService.
 * Holding the numbers (not just printed text) lets the tests check every total,
 * and toTable() turns them into an aligned console table.
 */
public class MonthlyReport {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
    private static final int BAR_WIDTH = 10;

    private final String childName;
    private final YearMonth month;
    private final EnumMap<Category, Long> spent = new EnumMap<>(Category.class);
    private final EnumMap<Category, Long> caps = new EnumMap<>(Category.class);   // missing key = no cap set
    private long totalReceived;
    private int failedSpends;

    /** Creates an empty report; ReportService fills it in. */
    MonthlyReport(String childName, YearMonth month) {
        this.childName = childName;
        this.month = month;
    }

    // ----- filled in by ReportService (package-private: only the service package can change a report) -----

    void setCategory(Category category, long spentPaise, Long capPaise) {
        spent.put(category, spentPaise);
        if (capPaise != null) {
            caps.put(category, capPaise);
        }
    }

    void setTotalReceived(long paise) {
        totalReceived = paise;
    }

    void setFailedSpends(int count) {
        failedSpends = count;
    }

    // ----- read by menus and tests -----

    /** @return successful spending in that category this month, in paise */
    public long getSpent(Category category) {
        return spent.getOrDefault(category, 0L);
    }

    /** @return the cap for that month (including any one-month raise), or null if no cap is set */
    public Long getCap(Category category) {
        return caps.get(category);
    }

    /** @return cap minus spent (never below 0), or null if no cap is set */
    public Long getRemaining(Category category) {
        Long cap = getCap(category);
        return (cap == null) ? null : Math.max(0, cap - getSpent(category));
    }

    /** @return percent of the cap used (a 0 cap counts as 100% used), or null if no cap is set */
    public Integer getPercentUsed(Category category) {
        Long cap = getCap(category);
        if (cap == null) {
            return null;
        }
        if (cap == 0) {
            return 100;   // nothing may be spent, so the category is "full"
        }
        return (int) (getSpent(category) * 100 / cap);
    }

    /**
     * How many of 10 "notes" are still left, for the GUI's note row: ceil(left * 10 / cap).
     * Rounding UP means any money left shows at least one note; only an empty category shows 0.
     *
     * @return 0 to 10, or null if no cap is set
     */
    public Integer notesLeft(Category category) {
        Long cap = getCap(category);
        if (cap == null) {
            return null;
        }
        if (cap == 0) {
            return 0;
        }
        long left = getRemaining(category);
        return (int) ((left * 10 + cap - 1) / cap);   // whole-number ceiling, no doubles
    }

    /** @return the money still left this month in the categories that have a cap (no-cap categories are not counted) */
    public long getTotalLeftInLimits() {
        long total = 0;
        for (Category c : Category.values()) {
            Long left = getRemaining(c);
            if (left != null) {
                total += left;
            }
        }
        return total;
    }

    /**
     * The report's finding in one sentence, used as the title of the Reports screen,
     * e.g. "Aarav has spent ₹2,350.00 this month, mostly on food". Uses the first name only.
     * "Mostly" is the category with the most spending (on a tie, the first in Category order).
     */
    public String headline() {
        String firstName = childName.split(" ")[0];
        boolean thisMonth = month.equals(YearMonth.now());
        long total = getTotalSpent();
        if (total == 0) {
            return firstName + (thisMonth ? " has not spent anything this month"
                    : " did not spend anything in " + month.format(MONTH_FORMAT));
        }
        Category most = Category.values()[0];
        for (Category c : Category.values()) {
            if (getSpent(c) > getSpent(most)) {
                most = c;
            }
        }
        String when = thisMonth ? " has spent " + MoneyUtil.format(total) + " this month"
                : " spent " + MoneyUtil.format(total) + " in " + month.format(MONTH_FORMAT);
        return firstName + when + ", mostly on " + most.name().toLowerCase();
    }

    /** @return total successful spending across all categories */
    public long getTotalSpent() {
        long total = 0;
        for (long amount : spent.values()) {
            total += amount;
        }
        return total;
    }

    /** @return money received from the parent this month (pocket money + approved requests) */
    public long getTotalReceived() {
        return totalReceived;
    }

    /** @return number of spends that were blocked or failed this month */
    public int getFailedSpends() {
        return failedSpends;
    }

    /** Text progress bar, e.g. progressBar(50) gives "[#####-----] 50%". Above 100% the bar stays full. */
    public static String progressBar(int percent) {
        int filled = Math.min(BAR_WIDTH, percent * BAR_WIDTH / 100);
        return "[" + "#".repeat(filled) + "-".repeat(BAR_WIDTH - filled) + "] " + percent + "%";
    }

    /** @return the report as an aligned console table */
    public String toTable() {
        StringBuilder sb = new StringBuilder();
        sb.append("Monthly report: ").append(childName).append(" - ").append(month.format(MONTH_FORMAT)).append('\n');
        String row = "%-8s %14s %14s %14s  %s%n";
        sb.append(String.format(row, "Category", "Spent", "Cap", "Remaining", "Used"));
        for (Category c : Category.values()) {
            Long cap = getCap(c);
            if (cap == null) {
                sb.append(String.format(row, c, MoneyUtil.format(getSpent(c)), "not set", "-", "(no cap set)"));
            } else {
                sb.append(String.format(row, c, MoneyUtil.format(getSpent(c)), MoneyUtil.format(cap),
                        MoneyUtil.format(getRemaining(c)), progressBar(getPercentUsed(c))));
            }
        }
        sb.append("Total spent: ").append(MoneyUtil.format(getTotalSpent()))
                .append("   Total received: ").append(MoneyUtil.format(totalReceived))
                .append("   Blocked/failed spends: ").append(failedSpends);
        return sb.toString();
    }
}
