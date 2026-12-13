package model;

/**
 * How a student pays someone. Every payment is SIMULATED: no real shop, bank or UPI network is contacted.
 * MERCHANT is a plain name ("College canteen"); the others are checked for the right FORMAT only.
 */
public enum PayMethod {
    MERCHANT("Shop or person"),
    MOBILE("Mobile number"),
    UPI("UPI ID"),
    BANK("Bank account + IFSC");

    private final String label;

    PayMethod(String label) {
        this.label = label;
    }

    /** @return the name shown on screen, e.g. "UPI ID" */
    public String getLabel() {
        return label;
    }
}
