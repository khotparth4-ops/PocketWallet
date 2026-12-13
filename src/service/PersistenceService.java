package service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.StandardOpenOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Saves the whole DataStore to one file and loads it back, using Java serialization.
 * DataStore is Serializable and holds everything (users, wallets, inboxes, ledger, requests and
 * the ID counters), so writing that ONE object writes all of it. File problems never crash the app.
 */
public class PersistenceService {

    /** The app's save file. The path is relative to the project folder, which the run scripts switch to. */
    public static final Path DEFAULT_SAVE_FILE = Paths.get("data", "wallet_data.ser");

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    // Only our own classes and the JDK's basic classes (java.base) may be rebuilt from the file;
    // anything else is refused. Reading arbitrary classes from a file is a known Java security risk.
    // maxdepth stops a tampered file nesting objects so deeply that reading it overflows the stack
    // (our real data is only about 10 levels deep).
    private static final ObjectInputFilter ONLY_OUR_CLASSES =
            ObjectInputFilter.Config.createFilter("maxdepth=50;model.*;service.*;util.*;java.base/*;!*");

    private final Path saveFile;
    private String loadWarning;   // why load() had to start fresh, or null if it did not
    private FileChannel lockChannel;   // open while this program holds data/wallet.lock
    private FileLock lock;

    /** @param saveFile where to save; the app uses DEFAULT_SAVE_FILE, tests use a temporary file */
    public PersistenceService(Path saveFile) {
        this.saveFile = saveFile;
    }

    /** @return true if a save file exists (false on the very first run) */
    public boolean saveFileExists() {
        return Files.exists(saveFile);
    }

    /**
     * Writes the store to the save file, creating the data folder if needed.
     * It writes a temporary file first and then moves it over the old save, so a crash halfway
     * through writing can never leave a half-written (corrupt) save file behind.
     *
     * @throws IOException if the file cannot be written; the caller warns the user and the app keeps running
     */
    public void save(DataStore store) throws IOException {
        writeSnapshot(snapshot(store));
    }

    /**
     * Turns the whole store into bytes in memory (Java serialization into a byte array). This is fast and
     * touches no file, so the desktop app can do it on the JavaFX thread and let AutoSaver write the bytes
     * to disk on a background thread: the two threads never share the live objects.
     */
    public static byte[] snapshot(DataStore store) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(store);
        }
        return bytes.toByteArray();
    }

    /**
     * Writes a snapshot to the save file. It writes a temporary file first and then moves it over the old save,
     * so a crash halfway through writing can never leave a half-written (corrupt) save file behind.
     * synchronized: only one thread at a time may write the file (the background saver and a final save on exit).
     */
    public synchronized void writeSnapshot(byte[] data) throws IOException {
        Path folder = saveFile.toAbsolutePath().getParent();
        Files.createDirectories(folder);
        Path temp = folder.resolve(saveFile.getFileName() + ".tmp");
        Files.write(temp, data);
        Files.move(temp, saveFile, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Loads the saved store.
     *
     * @return the saved data, or null when there is nothing usable: no file yet (first run) or a damaged file.
     *         A damaged file is renamed to wallet_data.corrupt.&lt;timestamp&gt; (kept, never deleted) and
     *         getLoadWarning() explains what happened.
     * @throws IOException if the file cannot be read AND cannot be moved aside (e.g. another program has it
     *                     locked). The app must then stop, or its next save would overwrite the real data.
     */
    public DataStore load() throws IOException {
        loadWarning = null;
        if (!Files.exists(saveFile)) {
            return null;   // first run: nothing has been saved yet
        }
        String problem;
        try {
            Object data = readFile();
            if (data instanceof DataStore) {
                return (DataStore) data;
            }
            problem = "it does not contain wallet data";
        } catch (IOException | ClassNotFoundException | RuntimeException e) {
            // IOException: damaged, cut-short or unreadable file (or a class refused by the filter).
            // ClassNotFoundException: the file names a class this version of the app does not have.
            // RuntimeException: some damaged files make Java's reader fail in other ways; never crash on them.
            problem = "it could not be read (" + e.getClass().getSimpleName() + ")";
        }
        moveDamagedFileAside(problem);
        return null;
    }

    /**
     * Makes sure only ONE copy of the app (console or desktop) uses the save file at a time. Each copy keeps
     * its own data in memory, so two copies would overwrite each other's saves.
     * Uses an operating-system lock on data/wallet.lock. The OS frees it automatically if the program
     * crashes or its window is closed, so a left-over lock file can never block the next start.
     *
     * @return true if this program now holds the lock; false if another copy is already running
     */
    public boolean lockForThisProgram() throws IOException {
        Path lockFile = saveFile.toAbsolutePath().resolveSibling("wallet.lock");
        Files.createDirectories(lockFile.getParent());
        lockChannel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            lock = lockChannel.tryLock();   // null = another program holds it
        } catch (OverlappingFileLockException e) {
            lock = null;                    // this same program already holds it
        }
        if (lock == null) {
            lockChannel.close();
            return false;
        }
        return true;
    }

    /** Releases the lock and deletes data/wallet.lock (normal exit). Safe to call even if never locked. */
    public void unlock() {
        try {
            if (lock != null) {
                lock.release();
                lockChannel.close();
                Files.deleteIfExists(saveFile.toAbsolutePath().resolveSibling("wallet.lock"));
            }
        } catch (IOException e) {
            // Not a problem: the OS releases the lock when the program ends anyway.
        }
        lock = null;
    }

    /** @return the warning from the last load(), or null if the last load had no problem */
    public String getLoadWarning() {
        return loadWarning;
    }

    // Reads the single object stored in the file. Kept separate so the file is CLOSED before
    // moveDamagedFileAside renames it (Windows cannot rename a file that is still open).
    private Object readFile() throws IOException, ClassNotFoundException {
        try (ObjectInputStream in = new ObjectInputStream(Files.newInputStream(saveFile))) {
            in.setObjectInputFilter(ONLY_OUR_CLASSES);
            return in.readObject();
        }
    }

    // Renames the bad file (e.g. wallet_data.corrupt.20261201-093000) so it is kept for inspection
    // and the app can start fresh without overwriting it. If even the rename fails, it throws, so the
    // app stops instead of later saving empty data over a file that may be fine but just locked.
    private void moveDamagedFileAside(String problem) throws IOException {
        String baseName = saveFile.getFileName().toString().replace(".ser", "");
        Path target = saveFile.resolveSibling(baseName + ".corrupt." + LocalDateTime.now().format(STAMP));
        try {
            Files.move(saveFile, target);
        } catch (IOException e) {
            throw new IOException("The save file " + saveFile + " has a problem (" + problem
                    + ") and could not be renamed either. Close any program using it (or move it away yourself)"
                    + " and start again. Nothing was changed.", e);
        }
        loadWarning = "The save file was damaged: " + problem + ". It was renamed to "
                + target.getFileName() + " and the app is starting with no data.";
    }
}
