/**
 * The kind of problem the audit found with a transaction.
 * Each constant has a short display name for use in report text and menus.
 * @author Andrew Zuniga
 */
public enum FindingType {

    /** The transaction repeats another one (same date, category and amount) */
    DUPLICATE("Duplicate"),

    /** The transaction's amount is far from what is typical for its category */
    ANOMALY("Anomaly");

	/** The text shown for this type in reports and menus; never null. */
    private final String displayName;
    
	/**
	 * Creates a finding type with the given display name.
	 *
	 * @param displayName the text to show for this type in reports and menus; must
	 *                    not be null
	 */
	FindingType(String displayName) {
        this.displayName = displayName;
    }
	
	/**
	 * Returns the display name of this finding type instead of the constant name,
	 * so {@code DUPLICATE} prints as "Duplicate".
	 *
	 * @return the display name, never null
	 */
    @Override
    public String toString() {
        return displayName;
    }
    
	/**
	 * Returns the display name of the given finding type. Equivalent to calling
	 * {@link #toString()} on it.
	 *
	 * @param type the finding type whose display name is wanted; must not be null
	 * @return the display name of {@code type}, never null
	 * @throws NullPointerException if {@code type} is null
	 */
    public static String getDisplayName(FindingType type) {
        return type.toString();
    }
}
