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
	 * @param entries the transactions to check
	 * @throws IllegalArgumentException if {@code entries} is null
	 * @return list of findings, one entry per anomalous transaction
	 * @author Bobby Lu
	 */
	private List<AuditFinding> findAnomalies(List<Transaction> entries) {
		// TODO: 

		if (entries == null)
			throw new IllegalArgumentException("Entries cannot be null");

		List<AuditFinding> anomalies = new ArrayList<>();
		
		//Layered map for monthlyTotals and monethlyEntries
		Map<String, Map<String, Long>> monthlyTotals = new HashMap<>();
		Map<String, Map<String, List<Transaction>>> monthlyEntries = new HashMap<>();
		for (Transaction transaction : entries) {

			// Prevents excluded categories from contributing to monthly total
			if (excludedCategories.contains(transaction.category()))
				continue;
			String month = transaction.date().substring(0, 2);
			boolean expense = transaction.amount() < 0;
			String groupKey = transaction.category().name() + (expense ? "_EXPENSE" : "_INCOME");

			// If the inner hashMap doesn't have every category key then it creates one;
			if (!monthlyTotals.containsKey(groupKey)) {
				monthlyTotals.put(groupKey, new HashMap<>());
			} // end of category key check

			Map<String, Long> categoryTotals = monthlyTotals.get(groupKey);
			// check for expense and transform it into absolute values

			long amount = Math.abs((long) transaction.amount());
			categoryTotals.put(month, categoryTotals.getOrDefault(month, 0L) + amount);
			
			if (!monthlyEntries.containsKey(groupKey)) {
			    monthlyEntries.put(groupKey, new HashMap<>());
			}

			Map<String, List<Transaction>> entriesByMonth = monthlyEntries.get(groupKey);

			if (!entriesByMonth.containsKey(month)) {
			    entriesByMonth.put(month, new ArrayList<>());
			}

			entriesByMonth.get(month).add(transaction);
		}
		// Looping through each keySet in monthly totals
		for (String groupKey : monthlyTotals.keySet()) {
			Map<String, Long> categoryTotals = monthlyTotals.get(groupKey);
			// Creates list of values without their keys
			List<Long> amounts = new ArrayList<>(categoryTotals.values());
			Collections.sort(amounts);
			// Skip this category/direction group if it has fewer than 3 observed months.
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
			// 2.5 is a arbitrary number used for proof on concept
			double highThreshold = median * 2.5;
			double lowThreshold = median / 2.5;
			
			for (String month : categoryTotals.keySet()) {
			    long monthlyAmount = categoryTotals.get(month);

			    if (monthlyAmount >= highThreshold || monthlyAmount <= lowThreshold) {
			    	String direction = groupKey.endsWith("_EXPENSE") ? "spending" : "income";
			    	String level = monthlyAmount >= highThreshold ? "above" : "below";
			    	
			    	long displayedMedian = Math.round(median);		    	
			    	String reason = "Monthly " + direction + " is " + level
			    			+ " typical average of $" + displayedMedian + ".";

			        List<Transaction> contributingEntries =
			                monthlyEntries.get(groupKey).get(month);

			        for (Transaction transaction : contributingEntries) {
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