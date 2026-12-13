package util;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/**
 * Makes readable, never-repeating IDs such as TXN0001, TXN0002, REQ0001.
 *
 * The counters are an INSTANCE field (not static) because one IdGenerator object is stored
 * inside DataStore and saved to file with it. Static fields are NOT saved by serialization,
 * so static counters would restart at 1 after every restart and create duplicate IDs.
 */
public class IdGenerator implements Serializable {

    private static final long serialVersionUID = 1L;

    // ID prefixes, one per kind of object.
    public static final String USER = "USR";
    public static final String WALLET = "WAL";
    public static final String TRANSACTION = "TXN";
    public static final String REQUEST = "REQ";
    public static final String NOTIFICATION = "NTF";

    // One counter per prefix: "TXN" -> 12 means the last transaction ID given out was TXN0012.
    private final Map<String, Integer> counters = new HashMap<>();

    /** Returns the next ID for a prefix: next("TXN") gives TXN0001, then TXN0002, and so on. */
    public String next(String prefix) {
        int number = counters.getOrDefault(prefix, 0) + 1;
        counters.put(prefix, number);
        return prefix + String.format("%04d", number);
    }
}
