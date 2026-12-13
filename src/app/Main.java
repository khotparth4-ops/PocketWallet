package app;

import config.AppInfo;
import exception.WalletException;
import service.DataStore;
import service.DemoDataLoader;
import service.PersistenceService;

import java.io.IOException;
import java.util.NoSuchElementException;
import java.util.Scanner;

/**
 * Starts the app: loads the saved data (or offers demo data on the first run), runs the menus,
 * and ALWAYS saves before exiting, however the program ends.
 */
public class Main {

    /** Program entry point. */
    public static void main(String[] args) {
        InputHelper input = new InputHelper(new Scanner(System.in));   // the ONE Scanner for the whole app
        PersistenceService files = new PersistenceService(PersistenceService.DEFAULT_SAVE_FILE);
        ConsoleUI ui = null;
        try {
            if (!files.lockForThisProgram()) {
                System.out.println("[!] " + ALREADY_RUNNING);
                return;   // the finally below does nothing: ui is still null and we hold no lock
            }
            ui = new ConsoleUI(loadData(files, input), files, input);
            ui.run();
        } catch (IOException e) {
            // The save file is unreadable AND cannot be moved aside. Stop WITHOUT saving (ui is still null),
            // so the real data is never overwritten with an empty store.
            System.out.println("[!] " + e.getMessage());
        } catch (NoSuchElementException e) {
            System.out.println();
            System.out.println("Input ended.");   // e.g. Ctrl+Z / Ctrl+D, or the end of piped test input
        } catch (RuntimeException e) {
            // Safety net for a bug nobody foresaw: a short message, never a stack trace.
            System.out.println("Unexpected error: " + e + ". The app will save and close.");
        } finally {
            // finally runs after a normal exit AND after either error above, so the data is always saved.
            if (ui != null) {
                ui.save();
                System.out.println("Data saved. Goodbye!");
            }
            files.unlock();
        }
    }

    /** Shown when another copy (console or desktop app) already holds data/wallet.lock. Also used by gui.PocketWalletApp. */
    public static final String ALREADY_RUNNING = AppInfo.APP_NAME + " is already running (console or desktop app)."
            + " Close it first: both use the same save file, and two copies would overwrite each other's data.";

    /**
     * Loads the save file. With no usable save (first run, or a damaged file), offers demo data.
     */
    public static DataStore loadData(PersistenceService files, InputHelper input) throws IOException {
        DataStore store = files.load();
        if (files.getLoadWarning() != null) {
            System.out.println("[!] " + files.getLoadWarning());
        }
        if (store != null) {
            return store;
        }
        if (input.readYesNo("No saved data found. Load demo data? (y/n): ")) {
            try {
                DataStore demo = DemoDataLoader.createDemoData();
                System.out.println(DemoDataLoader.loginInfo());
                return demo;
            } catch (WalletException e) {
                System.out.println("[!] Demo data could not be created (" + e.getMessage() + "). Starting empty.");
            }
        }
        return new DataStore();
    }
}
