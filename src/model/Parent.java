package model;

import config.Limits;
import exception.ChildLimitExceededException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A parent: adds money from the (simulated) bank and funds up to 5 children.
 * INHERITANCE: gets PIN, lock, inbox and wallet from User; adds only what is parent-specific.
 */
public class Parent extends User {

    private static final long serialVersionUID = 1L;

    // Stores IDs, not Student objects: the DataStore owns the objects, so each one exists once.
    private final List<String> childIds = new ArrayList<>();

    /** Creates a parent. Inputs must already be validated (AuthService does this). */
    public Parent(String userId, String name, String mobile, String pin, Wallet wallet) {
        super(userId, name, mobile, pin, wallet);
    }

    /** @return "PARENT" */
    @Override
    public String getRole() {
        return "PARENT";
    }

    /** @return true: a locked parent unlocks automatically after Limits.PARENT_AUTO_UNLOCK_MINUTES */
    @Override
    protected boolean canAutoUnlock() {
        return true;
    }

    /**
     * Links a child to this parent.
     *
     * @throws ChildLimitExceededException if the parent already has the maximum number of children
     */
    public void addChild(String studentId) throws ChildLimitExceededException {
        if (childIds.size() >= Limits.MAX_CHILDREN_PER_PARENT) {
            throw new ChildLimitExceededException("A parent can have at most "
                    + Limits.MAX_CHILDREN_PER_PARENT + " children.");
        }
        childIds.add(studentId);
    }

    /** @return true if the given student is this parent's child */
    public boolean isParentOf(String studentId) {
        return childIds.contains(studentId);
    }

    /** @return the children's user IDs as a read-only list */
    public List<String> getChildIds() {
        return Collections.unmodifiableList(childIds);
    }

    /** Unlinks a child (used when the parent removes the child's account). @return true if it was linked */
    public boolean removeChild(String studentId) {
        return childIds.remove(studentId);
    }
}
