package model;

import java.util.List;

/**
 * Anything that can receive in-app notifications.
 *
 * Why an interface? NotificationService only needs these three abilities; it does not care
 * whether the receiver is a Parent or a Student. Coding against this small contract
 * (abstraction) means the service works for any user type, including ones added later.
 */
public interface Notifiable {

    /** Puts a new notification in this receiver's inbox. */
    void addNotification(Notification notification);

    /** @return the notifications not seen yet, oldest first */
    List<Notification> getUnreadNotifications();

    /** Marks every notification in the inbox as seen. */
    void markAllRead();
}
