package model;

import java.io.Serializable;

/**
 * A student's visual savings jar / wishlist goal backed by funds held in their wallet.
 */
public class SavingsGoal implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String goalId;
    private final String title;
    private final long targetPaise;
    private long savedPaise;
    private final String colorKey;

    public SavingsGoal(String goalId, String title, long targetPaise, String colorKey) {
        this.goalId = goalId;
        this.title = title;
        this.targetPaise = targetPaise;
        this.savedPaise = 0L;
        this.colorKey = colorKey == null ? "travel" : colorKey;
    }

    public String getGoalId() {
        return goalId;
    }

    public String getTitle() {
        return title;
    }

    public long getTargetPaise() {
        return targetPaise;
    }

    public long getSavedPaise() {
        return savedPaise;
    }

    public void setSavedPaise(long savedPaise) {
        this.savedPaise = Math.max(0L, savedPaise);
    }

    public String getColorKey() {
        return colorKey;
    }

    public int getPercentComplete() {
        if (targetPaise <= 0) {
            return 100;
        }
        return (int) Math.min(100L, Math.round((savedPaise * 100.0) / targetPaise));
    }

    public boolean isComplete() {
        return targetPaise > 0 && savedPaise >= targetPaise;
    }
}
