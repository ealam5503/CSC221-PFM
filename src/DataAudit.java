import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

/**
 * Audits one year of a user's income and expense transactions, finding
 * duplicate and anomalous entries. Class does no console I/O and only returns
 * report text for the shared menu to display.
 *
 * @author Andrew Zuniga
 * @author Minghao Dong
 * @author Bobby Lu
 * @author Genesis Vejar
 */

public class DataAudit {

	/** Categories the audit skips; empty means everything is checked. */
	private final Set<Category> excludedCategories = new HashSet<>();

	/**
	 * Creates an auditor with no excluded categories. DataAudit holds the state of
	 * exclusions per object instance.
	 *
	 * @author Andrew Zuniga
	 * @author Minghao Dong
	 * @author Bobby Lu
	 * @author Genesis Vejar
	 */
	public DataAudit() {
		// Nothing to do: the exclusion set is initialized at its declaration.
		// Constructor included for JavaDoc.
	}
	/**
	 * Runs both checks (duplicates and anomalies) on the given year's entries,
	 * applying the current excluded categories, and returns the findings.
	 *
	 * @param entries the transactions of the selected year; must not be null
	 * @return the formatted report; a "no issues found" message if nothing was
	 *         flagged, never null
	 * @throws IllegalArgumentException if {@code entries} is null
	 * @author Andrew Zuniga
	 */
	public List<AuditFinding> getFindings(List<Transaction> entries) {
	    if (entries == null) {
	        throw new IllegalArgumentException("Entries can't be null");
	    }
	    List<AuditFinding> findings = new ArrayList<>();
	    findings.addAll(findAnomalies(entries));
	    findings.addAll(findDuplicates(entries));
	    return List.copyOf(findings);
	}
	/**
	 * Takes the entries and runs getFindings and returns the findings as a report
	 * text ready for the shared menu to display.
	 *
	 * @param entries the transactions of the selected year; must not be null
	 * @return the formatted report; a "no issues found" message if nothing was
	 *         flagged, never null
	 * @throws IllegalArgumentException if {@code entries} is null
	 * @author Andrew Zuniga
	 */
	public String runAudit(List<Transaction> entries) {
	    if (entries == null) {
	        throw new IllegalArgumentException("Entries can't be null");
	    }
	    List<AuditFinding> findings = getFindings(entries);
	    if (findings.isEmpty()) {
	        return "Data Audit found no anomalous or duplicate entries.";
	    }
	    return formatReport(findings);
	}

	/**
	 * Finds potential duplicate transactions, meaning the same date, category
	 * and amount appear more than once. Categories in the current exclusion set are
	 * skipped. Flagged transactions returned as a list of {@link AuditFinding}.
	 *
	 * @param entries the transactions to check
	 * @throws IllegalArgumentException if {@code entries} is null
	 * @return list of findings, one entry per duplicated transaction
	 * @author Genesis Vejar
	 */
	private List<AuditFinding> findDuplicates(List<Transaction> entries) {

		if (entries == null) { // If a null list is passed, throw an exception.
			throw new IllegalArgumentException("Entries can't be null");

		}
		
		//Holds an AuditFinding for each duplicate.
		List<AuditFinding> resultsAuditFindings = new ArrayList<>();

		
		for (int i = 0; i < entries.size(); i++) {

			Transaction currentTransaction = entries.get(i);
			
			//If a category is excluded from the audit, skip it.
			if (excludedCategories.contains(currentTransaction.category())) {
				continue;
			}

			for (int j = 0; j < i; j++) {
				
				//Check if two transactions are equal (same date, category and amount).
				if (entries.get(j).equals(currentTransaction)) {
					
					//Build a finding that describes this duplicate.
					AuditFinding findings = new AuditFinding(
							currentTransaction.date(), 
							currentTransaction.category(),
							currentTransaction.amount(), 
							FindingType.DUPLICATE,
							"Same date, category and amount as a previous entry");
					
					//Add the finding to the results list
					//Stop looking back, so the transaction is flagged once.
					resultsAuditFindings.add(findings);
					break;
				}

			}
		}
		
		//Return every duplicate found.
		return resultsAuditFindings;
	}

	/**
	 * Finds transactions whose amount is far from what is typical for their
	 * category. Categories in the current exclusion set are skipped. Income and
	 * expense entries are compared only against their own category. Flagged
	 * transactions returned as a list of {@link AuditFinding}.
	 *
	 * @bug Shortened and clarified the reason text for each finding (Issue #53)
	 * @bug Rounded median to whole dollars in anomaly reason text (Issue #68)
	 * @param entries the transactions to check
	 * @throws IllegalArgumentException if {@code entries} is null
	 * @return list of findings, one entry per anomalous transaction
	 * @author Bobby Lu
	 */
	private List<AuditFinding> findAnomalies(List<Transaction> entries) {
		
		if (entries == null)
			throw new IllegalArgumentException("Entries cannot be null");

		List<AuditFinding> anomalies = new ArrayList<>();
		
		//Group transactions by category and income/expense direction.
		Map<String, List<Transaction>> groupedEntries = new HashMap<>();

		for (Transaction transaction : entries) {

			//Skip transactions in excluded categories.
			if (excludedCategories.contains(transaction.category()))
				continue;
			boolean expense = transaction.amount() < 0;
			String groupKey = transaction.category().name() + (expense ? "_EXPENSE" : "_INCOME");

			//Create a transaction list if this group does not exist.
			if (!groupedEntries.containsKey(groupKey)) {
			    groupedEntries.put(groupKey, new ArrayList<>());
			}
			groupedEntries.get(groupKey).add(transaction);
			
		}
		//Check each category/direction group separately
		for (String groupKey : groupedEntries.keySet()) {
		    List<Transaction> categoryEntries = groupedEntries.get(groupKey);

		    List<Long> amounts = new ArrayList<>();

		    for (Transaction transaction : categoryEntries) {
		        amounts.add(Math.abs((long) transaction.amount()));
		    }
			Collections.sort(amounts);
			// Skip this category/direction group if it has fewer than 3 transactions.
			// anomaly checking
			if (amounts.size() < 3)
				continue;
			// median calculations
			double median;
			if (amounts.size() % 2 != 0) {
				median = amounts.get(amounts.size() / 2);
			} else {
				long leftMiddle = amounts.get(amounts.size() / 2 - 1);
				long rightMiddle = amounts.get(amounts.size() / 2);
				median = rightMiddle / 2.0 + leftMiddle / 2.0;
			}
			if (median == 0)
				continue;
			// Flag amounts at least 3 times or less than 1/3 of the median
			double highThreshold = median * 3;
			double lowThreshold = median / 3;
			int roundedMedian = (int) Math.round(median); // for display.
			
			for (Transaction transaction : categoryEntries) {
			    long amount = Math.abs((long) transaction.amount());

			    if (amount >= highThreshold || amount <= lowThreshold) {
			    	String direction = groupKey.endsWith("_EXPENSE") ? "spending" : "income";
			    	String level = amount >= highThreshold ? "above" : "below";
			    	
			    	String reason = "Individual " + direction
			    	        + " is significantly " + level
			    	        + " the category median of $" + roundedMedian;
			    	
			    	AuditFinding finding = new AuditFinding(
			                    transaction.date(),
			                    transaction.category(),
			                    transaction.amount(),
			                    FindingType.ANOMALY,
			                    reason
			            );
			            anomalies.add(finding);
			    }
			}
		} // end of keySet loop
		return anomalies;
	}

	/**
	 * Adds a category to the set of categories the audit will skip.
	 * Null category elements are ignored.
	 *
	 * @param categories the categories to exclude, pass Category Enum as a varargs.
	 * @throws IllegalArgumentException if {@code categories} is null
	 * @author Minghao Dong
	 */
	public void setExcludedCategories(Category... categories) {
		if (categories == null) {
		    throw new IllegalArgumentException("Categories cannot be null.");
		}
		
		for (Category n : categories)
			if (n != null) {
				excludedCategories.add(n);
			}
	}

	/**
	 * Returns the categories currently excluded from the audit.
	 *
	 * @return an unmodifiable set of excluded categories, never null
	 * @author Minghao Dong
	 */
	public Set<Category> getExcludedCategories() {
		return Set.copyOf(excludedCategories);
	}

	/**
	 * Removes all excluded categories so the next audit checks everything.
	 *
	 * @author Minghao Dong
	 */
	public void clearExcludedCategories() {
		excludedCategories.clear();
	}

	/**
	 * Turns findings into a formatted report text ready for the shared menu to
	 * display. Findings should be grouped sensibly (for example income and
	 * expense), and an empty list should produce a clear "no issues found" message.
	 *
	 * @bug Column width now sizes to the longest entry instead of a fixed width (Issue #53)
	 * @param findings the combined results of {@link #findDuplicates(List)} and
	 *                 {@link #findAnomalies(List)}; must not be null
	 * @throws IllegalArgumentException if {@code findings} is null
	 * @return the formatted report, never null
	 * @author Andrew Zuniga
	 */
	private static String formatReport(List<AuditFinding> findings) {
		StringBuilder report = new StringBuilder();
		
		// Store size of header title lengths, and compare to entry lengths for menu sizing.
		int dateMax = 4;
		int categoryMax = 8;
		int amountMax = 6;
		int reasonMax = 6;
		for (AuditFinding sizing : findings) {
			//Check for longest date string, recording length.
			if (dateMax < sizing.date().length())
				dateMax = sizing.date().length();
			//Check for longest category string, recording length.
			if (categoryMax < sizing.category().name().length())
				categoryMax = sizing.category().name().length();
			//Check for longest amount string, recording length.
			if (amountMax < String.valueOf(sizing.amount()).length())
				amountMax = String.valueOf(sizing.amount()).length();
			//Check for longest reason string, recording length.
			if (reasonMax < sizing.reason().length())
				reasonMax = sizing.reason().length();
		}
		
		
		report.append(
				String.format("%-" + dateMax + "s | %-" + categoryMax + "s | %-" + (amountMax + 2) + "s | %-9s | %s%n", "Date", "Category", "Amount", "Type", "Reason")); // Header
																																										// for
																																										// report
		report.append("-".repeat( dateMax + categoryMax + amountMax + reasonMax + 23 )).append(System.lineSeparator()); // Divider for report.
		List<AuditFinding> sorted = new ArrayList<>(findings); // Sort all findings.
		sorted.sort(Comparator.comparing(AuditFinding::category) // First by category.
				.thenComparing(AuditFinding::auditType) // Second by the audit finding type.
				.thenComparing(AuditFinding::date)); // Third by the date.
		for (AuditFinding entry : sorted) {
			report.append(String.format("%-" + dateMax + "s | %-" + categoryMax + "s | $ %" + amountMax + "s | %9s | %s%n", entry.date(), entry.category(),
					entry.amount(), entry.auditType().toString(), entry.reason()));
		}
		return report.toString();
	}
	
	/**
	 * Returns a copy of the entries with every flagged transaction removed.
	 * One copy of each duplicate is kept.
	 *
	 * @param entries the transactions of the selected year; must not be null
	 * @return a new list without flagged entries, never null
	 * @throws IllegalArgumentException if {@code entries} is null
	 * @author Andrew Zuniga
	 */
	public List<Transaction> removeFlagged(List<Transaction> entries) {
	    List<Transaction> cleaned = new ArrayList<>(entries == null ? List.of() : entries);
	    if (entries == null) {
	        throw new IllegalArgumentException("Entries can't be null");
	    }
	    for (AuditFinding f : getFindings(entries)) {
	        cleaned.remove(new Transaction(f.date(), f.category(), f.amount()));
	    }
	    return cleaned;
	}
}