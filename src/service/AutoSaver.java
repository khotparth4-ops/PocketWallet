package service;

import java.io.IOException;
import java.util.function.Consumer;

/**
 * Saves the data on a BACKGROUND THREAD, so the desktop window never freezes while the file is written.
 *
 * It is a classic producer / consumer:
 *  - the PRODUCER is the JavaFX thread: after every action it makes a snapshot (bytes, see
 *    PersistenceService.snapshot) and hands it over with requestSave(). That call only stores a reference.
 *  - the CONSUMER is the "autosave" daemon thread in run(): it waits (wait()) until there is a snapshot,
 *    takes it, and writes it to disk.
 * If several actions happen while one save is being written, only the NEWEST snapshot is kept: older ones
 * are out of date anyway, so writing them would be wasted work.
 *
 * Thread safety: the two threads share only the "pending" and "running" fields, and every access to them is
 * inside a synchronized method or block on this object. wait() and notifyAll() must be called while holding
 * that same lock, which is why they are inside synchronized code.
 */
public class AutoSaver implements Runnable {

    private final PersistenceService files;
    private final Consumer<IOException> onError;   // what to do if a save fails (the app shows a toast)
    private final Thread worker;

    private byte[] pending;          // the newest snapshot not yet written, or null
    private boolean running = true;
    private int savesWritten;        // how many snapshots reached the disk (for tests and the viva demo)

    /**
     * Creates the saver and starts its thread.
     *
     * @param onError called ON THE SAVER THREAD if writing fails; it must not touch JavaFX controls directly
     */
    public AutoSaver(PersistenceService files, Consumer<IOException> onError) {
        this.files = files;
        this.onError = onError;
        worker = new Thread(this, "autosave");
        // A daemon thread does not keep the program alive by itself. We still call shutdown() on exit,
        // which waits for the last save, so no data is lost.
        worker.setDaemon(true);
        worker.start();
    }

    /** Hands a new snapshot to the saver thread and wakes it up. Returns immediately (no disk work here). */
    public synchronized void requestSave(byte[] snapshot) {
        if (!running) {
            throw new IllegalStateException("AutoSaver has been shut down");
        }
        pending = snapshot;   // replaces an older unsaved snapshot: only the newest matters
        notifyAll();          // wake the saver thread if it is waiting in takeNext()
    }

    /** The saver thread's loop: wait for a snapshot, write it, repeat until shutdown() and nothing is left. */
    @Override
    public void run() {
        byte[] next;
        while ((next = takeNext()) != null) {
            try {
                files.writeSnapshot(next);   // slow part (disk), done WITHOUT holding our lock
                synchronized (this) {
                    savesWritten++;
                }
            } catch (IOException e) {
                onError.accept(e);
            }
        }
    }

    // Blocks until there is a snapshot to write, or returns null when shut down with nothing left to write.
    private synchronized byte[] takeNext() {
        while (pending == null && running) {
            try {
                wait();   // releases the lock while sleeping, so requestSave() can get in
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        byte[] next = pending;
        pending = null;
        return next;   // null only if !running and nothing is pending
    }

    /**
     * Stops the saver after it has written whatever is still pending, and waits (join) for its thread to end.
     * Called when the window closes, so the last change is always on disk before the program exits.
     *
     * @param waitMillis how long to wait at most for the last save
     */
    public void shutdown(long waitMillis) {
        synchronized (this) {
            running = false;
            notifyAll();
        }
        try {
            worker.join(waitMillis);   // wait for run() to finish its last write
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** @return how many snapshots have been written to disk so far */
    public synchronized int getSavesWritten() {
        return savesWritten;
    }

    /** @return true while the saver thread is still running */
    public boolean isAlive() {
        return worker.isAlive();
    }
}
