package service;

import model.Notifiable;
import model.Notification;
import model.NotificationType;
import util.IdGenerator;

/**
 * The ONE place that creates and delivers notifications (to the in-app inbox; simulated, no real SMS/push).
 * Every other service calls notify(...) instead of building Notification objects itself.
 */
public class NotificationService {

    private final DataStore store;

    /** @param store where users (and their inboxes) live */
    public NotificationService(DataStore store) {
        this.store = store;
    }

    /** Creates a notification and puts it in the user's inbox. */
    public void notify(String userId, NotificationType type, String message) {
        // Declared as the Notifiable interface: this code works for any receiver, Parent or Student.
        Notifiable receiver = store.getUser(userId);
        if (receiver == null) {
            return;   // cannot happen in normal use: IDs always come from our own store
        }
        String id = store.nextId(IdGenerator.NOTIFICATION);
        receiver.addNotification(new Notification(id, userId, type, message));
    }
}
