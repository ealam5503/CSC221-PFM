/**
 * The kind of problem the audit found with a transaction.
 *
 * @author Andrew Zuniga
 */
public enum FindingType {

    /** The transaction repeats another one (same date, category and amount) */
    DUPLICATE("Duplicate"),

    /** The transaction's amount is far from what is typical for its category */
    ANOMALY("Anomaly");
    
    private final String displayName;

	FindingType(String displayName) {
        this.displayName = displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static String getDisplayName(FindingType day) {
        return day.toString();
    }
}
