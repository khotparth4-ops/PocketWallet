package model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * One message in a user's in-app inbox. Simulated: no real SMS or push notification is sent.
 */
public class Notification implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");

    private final String id;
    private final String recipientId;
    private final NotificationType type;
    private final String message;
    private final LocalDateTime timestamp;
    private boolean read;   // the only field that changes: false until the user opens the inbox

    /** Creates an unread notification stamped with the current time. */
    public Notification(String id, String recipientId, NotificationType type, String message) {
        this.id = id;
        this.recipientId = recipientId;
        this.type = type;
        this.message = message;
        this.timestamp = LocalDateTime.now();
    }

    /** Marks this notification as seen. */
    public void markRead() {
        read = true;
    }

    /** @return true once the user has seen it */
    public boolean isRead() {
        return read;
    }

    /** @return the notification ID, e.g. NTF0003 */
    public String getId() {
        return id;
    }

    /** @return the user ID this message was sent to */
    public String getRecipientId() {
        return recipientId;
    }

    /** @return what kind of notification this is */
    public NotificationType getType() {
        return type;
    }

    /** @return the message text */
    public String getMessage() {
        return message;
    }

    /** @return when it was created */
    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    /** One line for the inbox screen, e.g. "[01-12-2026 10:30] LOW_BALANCE: Aarav's balance is low". */
    @Override
    public String toString() {
        return "[" + timestamp.format(TIME_FORMAT) + "] " + type + ": " + message;
    }
}
