import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

/**
 * Provides the shared console menu for an authenticated user.
 * Coordinates menu actions with the other teams' modules.
 *
 * @author Sam Strugger
 * @author Emmay Alam
 * @bug Fixed missing exit options in submenus (Issue #32)
 * @bug Fixed saved budget data being left behind when a username changes (Issue #87)
 */
public class MainMenu {
    private final Scanner scanner;
    private final Accounts accounts;

    private List<Integer> budgetYears = new ArrayList<>();
    private Storage storage;

    /**
     * Creates the main menu.
     *
     * @param scanner the shared console scanner
     * @param accounts the application's Accounts module
     * @param storage the signed-in user's budget storage
     * @author Sam Strugger
     */
    public MainMenu(Scanner scanner, Accounts accounts, Storage storage){
        this.scanner = scanner;
        this.accounts = accounts;
        this.storage = storage;
    }

    /**
     * Displays the main menu options for the authenticated user.
     *
     * @author Sam Strugger
     */
    public void displayMenu() {
        System.out.println();
        System.out.println("Personal Finance Manager");
        System.out.println("-----------------------");
        System.out.println("1. Upload annual data");
        System.out.println("2. Delete annual data");
        System.out.println("3. Generate annual report");
        System.out.println("4. Audit annual data");
        System.out.println("5. Sign out");
        System.out.println("6. Update account information");
        System.out.println("7. Delete account");
        System.out.println();
        System.out.print("Enter your selection: ");
    }

    /**
     * Reads the user's menu selection and calls the corresponding action.
     * Invalid selections are reported and requested again.
     *
     * @author Sam Strugger
     */
    public void handleMenuSelection() {
        while (true) {
            displayMenu();

            if (!scanner.hasNextLine()) {
                accounts.signOut();
                return;
            }

            int selection;
            try {
                selection = Integer.parseInt(scanner.nextLine().trim());
            } catch (NumberFormatException e) {
                System.err.println("Please enter a number between 1 and 7.");
                continue;
            }

            switch (selection) {
                case 1:
                    uploadAnnualData();
                    return;
                case 2:
                    deleteAnnualData();
                    return;
                case 3:
                    generateAnnualReport();
                    return;
                case 4:
                    auditAnnualData();
                    return;
                case 5:
                    signOut();
                    return;
                case 6:
                    updateAccountInfo();
                    return;
                case 7:
                    deleteUser();
                    return;
                default:
                    System.err.println("Please enter a number between 1 and 7.");
            }
        }
    }

    /**
     * Prompts the user to select one of their stored budget years.
     * The calling action must first check that stored years are available.
     *
     * @return the selected budget year, or 0 to return to the main menu
     * @throws IllegalStateException if no stored budget years exist or console input ends early
     * @author Sam Strugger
     */
    public int selectYear() {
        if (budgetYears.isEmpty()) {
            throw new IllegalStateException("No stored budget years are available.");
        }

        System.out.println();
        System.out.println("Stored budget years");
        System.out.println("-------------------");
        for (int i = 0; i < budgetYears.size(); i++) {
            System.out.println((i + 1) + ". " + budgetYears.get(i));
        }
        System.out.println("0. Return to main menu");

        while (true) {
            System.out.print("Select a year (0 to return to main menu): ");

            if (!scanner.hasNextLine()) {
                throw new IllegalStateException("Console input ended before a year was selected.");
            }

            int selection;
            try {
                selection = Integer.parseInt(scanner.nextLine().trim());
            } catch (NumberFormatException e) {
                System.err.println("Please enter a number between 0 and " + budgetYears.size() + ".");
                continue;
            }

            if (selection < 0 || selection > budgetYears.size()) {
                System.err.println("Please enter a number between 0 and " + budgetYears.size() + ".");
                continue;
            }

            if (selection == 0) return 0;
            return budgetYears.get(selection - 1);
        }
    }

    /**
     * Prompts for an annual CSV file and coordinates validation and storage.
     * Requests confirmation before overwriting an existing year's data and
     * lets the user skip invalid records or cancel the upload.
     * @throws InvalidPathException if the entered file path is syntactically invalid
     * @author Sam Strugger
     * @bug Fixed singular/plural record wording in upload feedback (Issue #69)
     */
    public void uploadAnnualData(){

        System.out.print("CSV file path (leave blank to cancel): ");

        if (!scanner.hasNextLine()){
            return;
        }

        String fileName = scanner.nextLine().trim();

        if (fileName.isEmpty()){
            System.out.println("Upload canceled.");
            return;
        }

        try {
            Path file = Path.of(fileName);

            if (file.getFileName() == null){
                System.err.println("Please enter a file path, not a root directory.");
                return;
            }

            // Use the project folder when only a filename is entered
            String inputDirectory = ".";
            if (file.getParent() != null){
                inputDirectory = file.getParent().toString();
            }

            Storage inputStorage = new Storage(inputDirectory);
            List<String> lines = inputStorage.readFile(file.getFileName().toString());

            if (lines.isEmpty()){
                System.err.println("The file is empty or could not be found.");
                return;
            }

            String header = lines.get(0);

            if (!Validation.headerValidate(header, header.split(",", -1).length)){
                System.err.println("Invalid header. Expected Date,Category,Amount.");
                return;
            }

            List<Transaction> transactions = new ArrayList<>();
            List<String> issues = new ArrayList<>();
            int year = -1;

            for (int i = 1; i < lines.size(); i++){
                String[] fields = lines.get(i).split(",", -1);
                int lineNumber = i + 1;

                if (fields.length != 3){
                    issues.add("Line " + lineNumber + ": Expected a date, category, and amount.");
                    continue;
                }

                for (int j = 0; j < fields.length; j++){
                    fields[j] = fields[j].trim();
                }

                if (!Validation.dateValidate(fields[0])){
                    issues.add("Line " + lineNumber + ": Invalid date. Use MM/DD/YYYY.");
                    continue;
                }

                String[] dateParts = fields[0].split("/");
                fields[0] = String.format("%02d/%02d/%s", Integer.parseInt(dateParts[0]), Integer.parseInt(dateParts[1]), dateParts[2]);

                if (!Validation.amountValidate(fields[2])){
                    issues.add("Line " + lineNumber + ": Amount must be a whole-dollar integer.");
                    continue;
                }

                int amount = Integer.parseInt(fields[2]);
                Category category = parseCategory(fields[1], amount);

                if (category == null || !Validation.categoryValidate(category.name())){
                    issues.add("Line " + lineNumber + ": Invalid category.");
                    continue;
                }

                boolean income = category == Category.COMPENSATION || category == Category.ALLOWANCE || category == Category.INVESTMENTS || category == Category.INCOME_OTHER;

                if ((income && amount <= 0) || (!income && amount >= 0)){
                    issues.add("Line " + lineNumber + ": Income must be positive and expenses must be negative.");
                    continue;
                }

                // Only a valid record can establish the budget year
                int recordYear = Integer.parseInt(dateParts[2]);
                if (year != -1 && recordYear != year){
                    issues.add("Line " + lineNumber + ": All records must be from " + year + ".");
                    continue;
                }

                year = recordYear;
                transactions.add(new Transaction(fields[0], category, amount));
            }

            System.out.println("Found " + transactions.size() + " valid " + (transactions.size() == 1 ? "record" : "records") + " and " + issues.size() + " invalid " + (issues.size() == 1 ? "record" : "records") + ".");
            boolean hasIssues = Validation.reportIssues(issues);

            if (transactions.isEmpty()){
                System.err.println("No valid transactions were found.");
                return;
            }

            System.out.println();
            System.out.println("Budget year: " + year);

            int previewCount = Math.min(5, transactions.size());
            for (int i = 0; i < previewCount; i++){
                Transaction transaction = transactions.get(i);
                System.out.println(transaction.date() + ", " + transaction.category().name().replace('_', ' ') + ", " + transaction.amount());
            }

            if (transactions.size() > previewCount){
                System.out.println("Showing the first " + previewCount + " of " + transactions.size() + " valid records.");
            }

            if (hasIssues && !confirmAction("Skip the invalid records and continue? (y/n): ")){
                System.out.println("Upload canceled.");
                return;
            }

            List<Integer> storedYears = storage.getBudgetYears();

            if (storedYears.contains(year)){
                if (!confirmAction("A budget for " + year + " already exists. Overwrite it? (y/n): ")){
                    System.out.println("Upload canceled.");
                    return;
                }
            }

            Budget budget = new Budget(year);
            for (Transaction transaction : transactions){
                budget.addTransaction(transaction.date(), transaction.category(), transaction.amount());
            }

            storage.saveBudget(budget);

            budgetYears = new ArrayList<>(storedYears);
            if (!budgetYears.contains(year)){
                budgetYears.add(year);
            }

            System.out.println("Saved " + transactions.size() + " " + (transactions.size() == 1 ? "record" : "records") + " for " + year + ".");

        } catch (InvalidPathException e) {
            System.err.println("Invalid file path: " + e.getMessage());

        } catch (IOException e) {
            System.err.println("Could not complete the upload: " + e.getMessage());
        }
    }

    /**
     * Converts a CSV category label to the shared category enum.
     *
     * @param categoryName the category text from the CSV
     * @param amount the amount used to distinguish income and expense Other
     * @return the matching category, or null if it is not recognized
     * @author Sam Strugger
     */
    private Category parseCategory(String categoryName, int amount){

        String categoryText = categoryName.trim();

        if (categoryText.equalsIgnoreCase("Other")){
            if (amount < 0) return Category.EXPENSE_OTHER;
            return Category.INCOME_OTHER;
        }

        for (Category category : Category.values()){
            String label = category.name().replace('_', ' ');

            if (categoryText.equalsIgnoreCase(label) || categoryText.equalsIgnoreCase(category.name())){
                return category;
            }
        }

        return null;
    }

    /**
     * Asks for a yes/no confirmation using the shared scanner.
     *
     * @param prompt the question to display
     * @return true for yes, false for no or end of input
     * @author Sam Strugger
     */
    private boolean confirmAction(String prompt){

        while (true){
            System.out.print(prompt);
            if (!scanner.hasNextLine()) return false;

            String answer = scanner.nextLine().trim();
            if (Validation.inputValidate(answer, Validation.InputType.YES_NO, 0, 0)){
                return answer.equalsIgnoreCase("y") || answer.equalsIgnoreCase("yes");
            }

            System.err.println("Please enter y or n.");
        }
    }

    /**
     * Prompts for a stored year and confirmation, then requests its deletion
     * through the Storage module.
     * @throws IllegalStateException if year selection cannot be completed
     * @author Sam Strugger
     * @author Asher Malik
     */
    public void deleteAnnualData() {
        if (storage == null) {
            System.err.println("Budget storage is not connected yet.");
            return;
        }

        try {
            List<Integer> storedYears = storage.getBudgetYears();
            if (storedYears == null) {
                System.err.println("Could not load the stored budget years.");
                return;
            }
            if (storedYears.isEmpty()) {
                System.out.println("No stored budget years are available to delete.");
                return;
            }

            budgetYears = storedYears;
            int year = selectYear();
            if (year == 0) return;
            System.out.println("Are you sure you want to delete budget data for " + year + "? (y/n)");
            if( !scanner.hasNextLine()){
                return;
            }
            String confirmation = scanner.nextLine().trim();
            if(!confirmation.equalsIgnoreCase("y") && !confirmation.equalsIgnoreCase("yes")){
                System.out.println("Deletion canceled.");
                return;
            }
            if (storage.deleteBudget(year)) {
                budgetYears.remove(Integer.valueOf(year));

                System.out.println("Budget data for " + year + " has been deleted.");

            } else {
                System.err.println("Could not delete the budget data for " + year + ".");
            }

        } catch (IOException e) {
            System.err.println("Could not read the budget data: " + e.getMessage());
        }catch (IllegalStateException e){
            System.err.println(e.getMessage());
        }

    }

    /**
     * Prompts for a stored year and console or CSV output, then coordinates
     * report generation with the Reports module.
     *
     * @throws IllegalStateException if year selection cannot be completed
     * @author Sam Strugger
     * @author Asher Malik
     * @author Emmay Alam
     * @bug Fixed UX punctuation inconsistencies in the main menu (Issue #34)
     * @bug Added year as an argument for Reports class to allow year reports from input (Issue #85)
     */
    public void generateAnnualReport() {
        if (storage == null) {
            System.err.println("Budget storage is not connected yet.");
            return;
        }

        try {
            List<Integer> storedYears = storage.getBudgetYears();
            if (storedYears == null) {
                System.err.println("Could not load the stored budget years.");
                return;
            }
            if (storedYears.isEmpty()) {
                System.out.println("No stored budget years are available to report.");
                return;
            }

            budgetYears = storedYears;
            int year = selectYear();
            if (year == 0) return;

            Budget budget = storage.getBudget(year);

            if (budget == null) {
                System.err.println("No budget data found for " + year + ".");
                return;
            }

            System.out.println("Select report output format:");
            System.out.println("1. Display report to console");
            System.out.println("2. Export report to csv file");
            System.out.println("0. Return to main menu");
            System.out.print("Enter your choice (0-2): ");

            if(!scanner.hasNextLine()){
                return;
            }

            String choice = scanner.nextLine().trim();
            if (choice.equals("0")) return;

            Reports reportGenerator = new Reports(new ArrayList<>(budget.getAllTransactions()), year);
            if(choice.equals("1")){
                reportGenerator.generateAnnualReport();
            }else if (choice.equals("2")){
                reportGenerator.exportReportToCSV();
            }else{
                System.err.println("Invalid Selection. Canceled generating report.");
            }

        } catch (IOException e) {
            System.err.println("Could not read the budget data: " + e.getMessage());
        } catch (IllegalStateException e) {
            System.err.println(e.getMessage());
        }

    }

    /**
     * Runs the audit submenu for a selected year's entries.
     * Provides options to run an audit, choose excluded categories, clear
     * exclusions, and choose a different year. Displays current exclusions
     * and the formatted report supplied by the Data Audit module.
     *
     * @throws IllegalStateException if year selection cannot be completed
     * @author Emmay Alam
     * @author Sam Strugger
     * @author Asher Malik
     * @bug Category presented in "Exclude category" sub menu are off by one character space starting at option 10 (Issue #36)
     * @bug Although not critical, it would be beneficial to shrink the option menu when excluding a category (Issue #37)
     */
    public void auditAnnualData() {
        if (storage == null) {
            System.err.println("Budget storage is not connected yet.");
            return;
        }

        try {
            List<Integer> storedYears = storage.getBudgetYears();
            if (storedYears == null) {
                System.err.println("Could not load the stored budget years.");
                return;
            }
            if (storedYears.isEmpty()) {
                System.out.println("No stored budget years are available to audit.");
                return;
            }

            budgetYears = storedYears;
            int year = selectYear();
            if (year == 0) return;
            DataAudit dataAudit = new DataAudit();
            Category[] categories = Category.values();

            while (true) {
                System.out.println();
                System.out.println("Data audit for " + year);
                System.out.println("-------------------");
                System.out.print("Excluded categories: ");
                if (dataAudit.getExcludedCategories().isEmpty()) {
                    System.out.println("None");
                } else {
                    for (Category category : categories) {
                        if (dataAudit.getExcludedCategories().contains(category)) {
                            System.out.print(category.name().replace('_', ' ') + "; ");
                        }
                    }
                    System.out.println();
                }
                System.out.println("1. Run audit");
                System.out.println("2. Exclude categories");
                System.out.println("3. Clear excluded categories");
                System.out.println("4. Choose a different year");
                System.out.println("5. Return to main menu");
                System.out.print("Enter your selection: ");

                if (!scanner.hasNextLine()) {
                    return;
                }

                int selection;
                try {
                    selection = Integer.parseInt(scanner.nextLine().trim());
                } catch (NumberFormatException e) {
                    System.err.println("Please enter a number between 1 and 5.");
                    continue;
                }

                switch (selection) {
                    case 1:
                        Budget budget = storage.getBudget(year);
                        if (budget == null) {
                            System.err.println("Could not load the budget for " + year + ".");
                            break;
                        }
                        List<Transaction> entries = budget.getAllTransactions();
                        if (entries == null) {
                            System.err.println("Could not load the transactions for " + year + ".");
                            break;
                        }
                        System.out.println();
                        System.out.println("Audit results for " + year + ":");
                        System.out.println(dataAudit.runAudit(entries));
                        if (dataAudit.getFindings(entries).isEmpty()){
                            System.out.print("Press Enter to return to the audit menu: ");
                            if (!scanner.hasNextLine()) return;
                            scanner.nextLine();
                        } else {
                            removeAuditFindings(budget, dataAudit);
                        }
                        break;
                    case 2:
                        while (true) {
                            List<Category> available = new ArrayList<>();
                            for(Category c : categories){
                                if(!dataAudit.getExcludedCategories().contains(c)){
                                    available.add(c);
                                }
                            }
                            if(available.isEmpty()){
                                System.out.println("All categories are already excluded");
                                break;
                            }
                            System.out.println();
                            for (int i = 0; i < available.size(); i++) {
                                System.out.printf("%2d. %s%n", (i + 1), available.get(i).name().replace('_', ' '));
                            }
                            System.out.printf("%2d. Return to audit menu%n", 0);
                            System.out.print("Select a category to exclude (0 to return to audit menu): ");
                            if (!scanner.hasNextLine()) {
                                return;
                            }

                            int categorySelection;
                            try {
                                categorySelection = Integer.parseInt(scanner.nextLine().trim());
                            } catch (NumberFormatException e) {
                                System.err.println("Please enter a number between 0 and " + available.size() + ".");
                                continue;
                            }

                            if (categorySelection == 0) {
                                break;
                            }
                            if (categorySelection < 0 || categorySelection > available.size()) {
                                System.err.println("Please enter a number between 0 and " + available.size() + ".");
                                continue;
                            }

                            Category category = available.get(categorySelection-1);
                            dataAudit.setExcludedCategories(category);
                            System.out.println("Excluded " + category.name().replace('_', ' ') + ".");
                        }
                        break;
                    case 3:
                        dataAudit.clearExcludedCategories();
                        System.out.println("All categories will be included in the audit.");
                        break;
                    case 4:
                        year = selectYear();
                        if (year == 0) return;
                        break;
                    case 5:
                        return;
                    default:
                        System.err.println("Please enter a number between 1 and 5.");
                }
            }
        } catch (IOException e) {
            System.err.println("Could not read the budget data: " + e.getMessage());
        } catch (IllegalStateException e) {
            System.err.println(e.getMessage());
        }
    }

    /**
     * Lets the user remove flagged transactions one at a time and saves each
     * confirmed removal. Findings are checked again after each removal.
     *
     * @param budget the budget being audited
     * @param dataAudit the auditor with the user's category exclusions
     * @author Sam Strugger
     */
    private void removeAuditFindings(Budget budget, DataAudit dataAudit){

        while (true){
            List<AuditFinding> findings = dataAudit.getFindings(budget.getAllTransactions());
            if (findings.isEmpty()){
                System.out.println("No flagged transactions remain.");
                return;
            }

            System.out.println();
            System.out.println("Flagged transactions");
            for (int i = 0; i < findings.size(); i++){
                AuditFinding finding = findings.get(i);
                System.out.printf("%d. %s | %s | $%d | %s%n", i + 1, finding.date(),
                        finding.category().name().replace('_', ' '), finding.amount(), finding.auditType());
            }
            System.out.println("0. Return to audit menu");
            System.out.print("Choose a transaction to remove (0 to keep the remaining entries): ");
            if (!scanner.hasNextLine()) return;

            int selection;
            try {
                selection = Integer.parseInt(scanner.nextLine().trim());
            } catch (NumberFormatException e) {
                System.err.println("Please enter a number between 0 and " + findings.size() + ".");
                continue;
            }
            if (selection == 0) return;
            if (selection < 0 || selection > findings.size()){
                System.err.println("Please enter a number between 0 and " + findings.size() + ".");
                continue;
            }
            if (!confirmAction("Remove this transaction from the saved budget? (y/n): ")) continue;

            AuditFinding finding = findings.get(selection - 1);
            budget.removeTransaction(new Transaction(finding.date(), finding.category(), finding.amount()));
            try {
                storage.saveBudget(budget);
            } catch (IOException e) {
                System.err.println("Could not save the removal: " + e.getMessage());
                return;
            }
            System.out.println("Transaction removed and budget saved.");
        }
    }


    /**
     * Displays the accounts submenu so the signed-in user can update
     * their username, password, or security question
     *
     * @author Asher Malik
     * @author Sam Strugger
     * @bug Updating user account information is not available (Issue #38)
     * @bug Fixed account submenu capitalization (Issue #73)
     */
    public void updateAccountInfo(){
        if(accounts == null){
            System.err.println("Accounts module is not connected yet");
            return;
        }

        if(!accounts.isSignedIn()){
            System.err.println("No user is currently signed in");
            return;
        }

        while(true) {
            System.out.println();
            System.out.println("Update Account Information");
            System.out.println("--------------------------");
            System.out.println("1. Change username");
            System.out.println("2. Change password");
            System.out.println("3. Change security question");
            System.out.println("4. Return to main menu");
            System.out.print("Enter your selection: ");


            if (!scanner.hasNextLine()) {
                return;
            }

            String input = scanner.nextLine().trim();
            if (!Validation.inputValidate(input, Validation.InputType.MENU_CHOICE, 1, 4)) {
                System.err.println("Please enter a number between 1 and 4");
                continue;
            }

            int selection = Integer.parseInt(input);

            switch(selection){
                case 1:
                    changeUsername();
                    break;
                case 2:
                    changePassword();
                    break;
                case 3:
                    changeSecretQuestion();
                    break;
                case 4:
                    return;
            }

        }
    }

    /**
     * Prompts for the current password and a new username, then changes the
     * username through the Accounts module. The user's saved budget data is
     * moved to the folder for the new username first, and moved back if the
     * change fails, so the data always stays with the account. A username is
     * refused if another account has it, or if saved data from an earlier
     * account is still kept under that name.
     *
     * @author Asher Malik
     * @author Emmay Alam
     */

    public void changeUsername(){
        if (!accounts.isSignedIn()){
            System.err.println("Sign in before changing your username.");
            return;
        }

        System.out.print("Current password (leave blank to cancel): ");
        if (!scanner.hasNextLine()) return;

        String currentPassword = scanner.nextLine();
        if (currentPassword.isEmpty()) return;

        System.out.println("New username must be 3 to 20 letters, digits, or underscores, starting with a letter.");

        while (true){
            System.out.print("New username (leave blank to cancel): ");
            if (!scanner.hasNextLine()) return;

            String newUserName = scanner.nextLine().trim();
            if (newUserName.isEmpty()) return;

            String reason = Validation.rejectionReason(newUserName, Validation.InputType.USERNAME);
            if(reason != null){
                System.err.println("Invalid username (" + reason + ")");
                continue;
            }

            String oldUserName = accounts.getCurrentUserName();
            if (newUserName.equals(oldUserName)){
                System.err.println("Choose a username different from your current username.");
                continue;
            }
            if (accounts.userExists(newUserName)){
                System.err.println(Main.USERNAME_TAKEN_ERROR);
                continue;
            }

            Path oldDirectory = Main.dataDirectory(oldUserName);
            Path newDirectory = Main.dataDirectory(newUserName);
            boolean sameFolder = isSameFolder(oldDirectory, newDirectory);
            if (Files.exists(newDirectory) && !sameFolder){
                System.err.println(Main.USERNAME_UNAVAILABLE_ERROR);
                continue;
            }

            // Move the data first so a failed move leaves the account unchanged
            boolean moved = false;
            if (Files.exists(oldDirectory) && !sameFolder){
                try {
                    Files.move(oldDirectory, newDirectory);
                    moved = true;
                } catch (IOException e) {
                    System.err.println("Could not move your saved budget data. Your username has not been changed.");
                    return;
                }
            }

            Accounts.AccountOperationResult result;
            try {
                result = accounts.changeUsername(currentPassword, newUserName);
            } catch (UncheckedIOException e) {
                if (moved) restoreDataFolder(newDirectory, oldDirectory);
                System.err.println("Could not save the username change: " + e.getMessage());
                return;
            }

            if (result == Accounts.AccountOperationResult.SUCCESS){
                storage = new Storage(newDirectory.toString());
                System.out.println("Your username has been changed.");
                return;
            }

            if (moved) restoreDataFolder(newDirectory, oldDirectory);

            if (result == Accounts.AccountOperationResult.WRONG_PASSWORD){
                System.err.println("The current password was incorrect. Your username has not been changed.");
            } else if (result == Accounts.AccountOperationResult.SAME_AS_OLD_USERNAME){
                System.err.println("Choose a username different from your current username.");
                continue;
            } else if (result == Accounts.AccountOperationResult.USERNAME_TAKEN){
                System.err.println(Main.USERNAME_TAKEN_ERROR);
                continue;
            } else {
                System.err.println("Sign in before changing your username.");
            }
            return;
        }
    }

    /**
     * Checks whether two data folder paths lead to the same folder, which
     * happens on Windows and macOS when usernames differ only in capitals.
     *
     * @param first one data folder path
     * @param second the other data folder path
     * @return true if both folders exist and are the same folder, false otherwise
     * @author Emmay Alam
     */
    private static boolean isSameFolder(Path first, Path second){
        try {
            return Files.exists(first) && Files.exists(second) && Files.isSameFile(first, second);
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Moves a user's saved budget data back to its original folder after a
     * username change fails. If that is not possible, tells the user where
     * the data is so it can be recovered by hand.
     *
     * @param movedTo the folder the data was moved to
     * @param original the folder the data came from
     * @author Emmay Alam
     */
    private static void restoreDataFolder(Path movedTo, Path original){
        try {
            Files.move(movedTo, original);
        } catch (IOException e) {
            System.err.println("Your saved budget data could not be moved back. It is in " + movedTo.toAbsolutePath() + ".");
        }
    }


    /**
     * Verifies the current password, then lets the user select a preset or
     * custom security question and enter an answer. Uses the same input and
     * navigation helpers as registration; blank input opens the options.
     *
     * @author Asher Malik
     * @author Sam Strugger
     * @bug Added password verification, question choices, cancellation and retries (Issue #73)
     */
    public void changeSecretQuestion(){
        if (!accounts.isSignedIn()){
            System.err.println("Sign in before changing your security question.");
            return;
        }

        String currentPassword = null;
        String newQuestion = null;
        int step = 0;

        while (true){
            Main.StepResult result;
            switch (step){
                case 0:
                    result = Main.readStep(scanner, "Current password", Validation.InputType.PASSWORD, "Incorrect password. Please try again.", false);
                    break;
                case 1:
                    result = Main.chooseSecretQuestion(scanner);
                    break;
                default:
                    result = Main.readStep(scanner, "New security answer", Validation.InputType.TEXT, "Enter 1 to 100 characters without commas or double quotes.", true);
                    break;
            }

            if (result.action() == Main.Action.EXIT || result.action() == Main.Action.MENU) return;
            if (result.action() == Main.Action.BACK){
                step--;
                continue;
            }

            switch (step){
                case 0:
                    if (!accounts.signIn(accounts.getCurrentUserName(), result.value())){
                        System.err.println("The current password was incorrect. Please try again.");
                        continue;
                    }
                    currentPassword = result.value();
                    break;
                case 1:
                    newQuestion = result.value();
                    break;
                default:
                    try{
                        if (accounts.changeSecretQuestion(currentPassword, newQuestion, result.value())){
                            System.out.println("Security question updated successfully.");
                        } else {
                            System.err.println("The security question was not changed.");
                        }
                    }catch (UncheckedIOException e){
                        System.err.println("Could not save updated account information: " + e.getMessage());
                    }
                    return;
            }
            step++;
        }
    }



    /**
     * Prompts the signed-in user for their current password and a new password.
     * Blank input returns to the main menu without making a change.
     *
     * @bug Added access to signed-in password changes (Issue #38)
     * @author Sam Strugger
     */
    public void changePassword(){

        if (!accounts.isSignedIn()){
            System.err.println("Sign in before changing your password.");
            return;
        }

        System.out.print("Current password (leave blank to cancel): ");
        if (!scanner.hasNextLine()) return;

        String currentPassword = scanner.nextLine();
        if (currentPassword.isEmpty()) return;

        System.out.println("New passwords must have at least " + Validation.MIN_PASSWORD_LENGTH + " characters with no spaces.");

        while (true){
            System.out.print("New password (leave blank to cancel): ");
            if (!scanner.hasNextLine()) return;

            String newPassword = scanner.nextLine();
            if (newPassword.isEmpty()) return;

            if (!Validation.inputValidate(newPassword, Validation.InputType.PASSWORD, 0, 0)){
                System.err.println("Use at least " + Validation.MIN_PASSWORD_LENGTH + " characters with no spaces.");
                continue;
            }
            try {
                Accounts.AccountOperationResult result = accounts.changePassword(currentPassword, newPassword);
                if (result == Accounts.AccountOperationResult.SUCCESS){
                    System.out.println("Your password has been changed.");
                } else if (result == Accounts.AccountOperationResult.WRONG_PASSWORD){
                    System.err.println("The current password was incorrect. Your password has not been changed.");
                } else if (result == Accounts.AccountOperationResult.SAME_AS_OLD_PASSWORD){
                    System.err.println("Choose a password different from your current password.");
                    continue;
                } else {
                    System.err.println("Sign in before changing your password.");
                }
            } catch (UncheckedIOException e) {
                System.err.println("Could not save the password change: " + e.getMessage());
            }
            return;
        }
    }

    /**
     * Confirms account deletion with the signed-in user's password, then
     * requests removal of their saved budgets through Storage.
     * Blank input or declining confirmation returns to the main menu.
     *
     * @author Sam Strugger
     */
    public void deleteUser(){

        if (!accounts.isSignedIn()){
            System.err.println("Sign in before deleting your account.");
            return;
        }

        System.out.println("Deleting your account will also remove all of your saved budget data.");
        System.out.print("Password (leave blank to cancel): ");
        if (!scanner.hasNextLine()) return;

        String password = scanner.nextLine();
        if (password.isEmpty()) return;

        if (!confirmAction("Delete your account and saved budget data? (y/n): ")){
            System.out.println("Account deletion canceled.");
            return;
        }

        try {
            if (!accounts.deleteUser(password)){
                System.err.println("Incorrect password. Your account has not been deleted.");
                return;
            }
        } catch (UncheckedIOException e) {
            System.err.println("Could not save the account deletion: " + e.getMessage());
            return;
        }

        budgetYears = new ArrayList<>();
        try {
            storage.deleteData();
            System.out.println("Your account has been deleted.");
        } catch (IOException e) {
            System.err.println("Your account was deleted, but saved budget data could not be removed: " + e.getMessage());
        }
    }

    /**
     * Requests sign-out through the Accounts module and leaves the
     * authenticated menu.
     *
     * @author Sam Strugger
     * @author Asher Malik
     */
    public void signOut() {

        if (accounts == null) {
            System.err.println("Accounts module is not connected.");
            return;
        }

        accounts.signOut();
        System.out.println("You have been signed out successfully.");
    }
}
