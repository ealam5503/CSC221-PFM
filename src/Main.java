import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Scanner;

/**
 * Entry point for the Personal Finance Manager application.
 * Coordinates authentication and entry into the shared main menu.
 *
 * @author Emmay Alam
 * @author Sam Strugger
 * @bug Fixed unclear username requirements and rejection message (Issue #30)
 * @bug Added a preset secret question menu with a custom question option (Issue #31)
 * @bug Added options to go back a step or return to the main menu during account creation (Issue #32)
 * @bug Fixed delayed rejection of an incorrect secret answer during password reset (Issue #41)
 * @bug Added options to leave sign-in and password reset, and retry after a failed attempt (Issue #48)
 * @bug Fixed saved budget data being left behind when a username changes (Issue #TBD)
 */
public class Main {
    /** Folder that holds every user's budget data, one subfolder per username. */
    private static final String DATA_FOLDER = "data";

    /** Username requirements, shown before a new username is chosen. */
    private static final String USERNAME_REQUIREMENTS = "Usernames must be 3 to 20 letters, digits, or underscores, starting with a letter. Spaces are not allowed.";

    /** Message shown when a chosen username belongs to another account. */
    static final String USERNAME_TAKEN_ERROR = "That username is already taken.";

    /** Message shown when a chosen username has saved data left over from an earlier account. */
    static final String USERNAME_UNAVAILABLE_ERROR = "That username is not available.";

    /** Message shown when an entered username is rejected. */
    private static final String USERNAME_ERROR = "Use 3 to 20 letters, digits, or underscores, starting with a letter. Spaces are not allowed.";

    /**
     * Preset secret questions offered during account creation and updates.
     * Entries must not contain commas or double quotes, matching the rules for custom questions.
     */
    private static final String[] SECRET_QUESTIONS = {
        "What was the name of your first pet?",
        "What city were you born in?",
        "What was the name of your elementary school?",
        "What is your mother's maiden name?",
        "What was the make of your first car?"
    };

    /** Hint added to every step prompt, explaining how to reach the navigation options. */
    private static final String OPTIONS_HINT = " (leave blank for options): ";

    /** Message shown when an entered password is rejected. */
    private static final String PASSWORD_ERROR = "Use at least " + Validation.MIN_PASSWORD_LENGTH + " characters with no spaces.";

    /** Message shown when a secret question or answer is rejected. */
    private static final String TEXT_ERROR = "Enter 1 to 100 characters without commas or double quotes.";

    /** Hint shown before a secret answer is entered during a password reset. */
    private static final String ANSWER_HINT = "Answers are not case-sensitive.";

    /** Requirements shown before a new password is chosen during a password reset. */
    private static final String NEW_PASSWORD_REQUIREMENTS = PASSWORD_ERROR + " Your new password must be different from your current password.";

    /** Message shown when no account matches the entered username during a password reset. */
    private static final String NO_ACCOUNT_ERROR = "No account was found with that username. Please try again.";

    /** Message shown when the secret answer is incorrect during a password reset. */
    private static final String WRONG_ANSWER_ERROR = "The secret answer was incorrect. Please try again.";

    /** Message shown when another user is signed in during a password reset. */
    private static final String DIFFERENT_USER_ERROR = "Sign out before resetting another account's password.";

    /** What the user chose to do at a step. */
    enum Action {
        /** The user entered a valid value. */
        VALUE,
        /** The user chose to go back to the previous step. */
        BACK,
        /** The user chose to return to the main menu. */
        MENU,
        /** Console input ended. */
        EXIT
    }

    /**
     * The outcome of one step: either the value entered or the navigation
     * choice the user made instead.
     *
     * @param action what the user chose to do
     * @param value the entered value when action is VALUE, otherwise null
     */
    record StepResult(Action action, String value) {
        /**
         * Creates a result holding an entered value.
         *
         * @param value the validated value
         * @return the step result
         */
        static StepResult of(String value) {
            return new StepResult(Action.VALUE, value);
        }

        /**
         * Creates a result holding a navigation choice.
         *
         * @param action the navigation choice
         * @return the step result
         */
        static StepResult of(Action action) {
            return new StepResult(action, null);
        }
    }

    /**
     * Prevents creating instances of the application entry point.
     *
     * @author Sam Strugger
     */
    private Main() {
    }

    /**
     * Starts the application. No command-line arguments are required.
     *
     * @param args command-line arguments; unused
     * @throws UncheckedIOException if an I/O error occurs while accessing account data
     * @author Emmay Alam
     * @author Sam Strugger
     */
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            Accounts accounts;

            try {
                accounts = new Accounts(Accounts.USERS_FILE_NAME);
            } catch (IllegalArgumentException e) {
                System.err.println("Could not load saved accounts: " + e.getMessage());
                return;
            }

            while (true) {
                System.out.println();
                System.out.println("Welcome to Personal Finance Manager");
                System.out.println("-----------------------------------");
                System.out.println("1. Sign in");
                System.out.println("2. Create an account");
                System.out.println("3. Reset password");
                System.out.println("4. Exit");
                System.out.print("Enter your selection: ");

                if (!scanner.hasNextLine()) {
                    return;
                }

                String input = scanner.nextLine().trim();
                if (!Validation.inputValidate(input, Validation.InputType.MENU_CHOICE, 1, 4)) {
                    System.err.println("Please enter a number between 1 and 4.");
                    continue;
                }

                int selection = Integer.parseInt(input);

                switch (selection) {
                    case 1:
                        if (!signIn(scanner, accounts)) {
                            return;
                        }
                        break;

                    case 2:
                        if (!createAccount(scanner, accounts)) {
                            return;
                        }
                        break;

                    case 3:
                        if (!resetPassword(scanner, accounts)) {
                            return;
                        }
                        break;

                    case 4:
                        System.out.println("Goodbye.");
                        return;
                }

                if (accounts.isSignedIn()) {
                    Storage storage = new Storage(dataDirectory(accounts.getCurrentUserName()).toString());

                    MainMenu menu = new MainMenu(scanner, accounts, storage);

                    while (accounts.isSignedIn()) {
                        menu.handleMenuSelection();
                    }
                }
            }
        } catch (UncheckedIOException e) {
            System.err.println("Could not access the accounts file: " + e.getMessage());
        }
    }

    /**
     * Gives the folder where a user's budget data is kept.
     *
     * @param userName the username whose folder is wanted
     * @return the path of that user's data folder
     * @author Emmay Alam
     */
    static Path dataDirectory(String userName) {
        return Path.of(DATA_FOLDER, userName);
    }

    /**
     * Walks the user through signing in: username, then password.
     * A failed attempt shows a rejection message and starts again at the
     * username. A blank entry at any step opens the navigation options.
     *
     * @param scanner the shared console scanner
     * @param accounts the application's Accounts module
     * @return false if console input ended, true otherwise
     * @author Emmay Alam
     * @author Asher Malik
     * @bug Inputting incorrect username/password during sign-in is unnecessarily blocked by validation (Issue #47)
     */
    private static boolean signIn(Scanner scanner, Accounts accounts) {
        String userName = null;
        int step = 0;

        while (true) {
            StepResult result;
            if (step == 0) {
                result = readUnvalidatedStep(scanner, "Username", true, false);
            } else {
                result = readUnvalidatedStep(scanner, "Password", false, true);
            }

            if (result.action() == Action.EXIT) {
                return false;
            }
            if (result.action() == Action.MENU) {
                return true;
            }
            if (result.action() == Action.BACK) {
                step--;
                continue;
            }

            if (step == 0) {
                userName = result.value();
                step = 1;
                continue;
            }

            String password = result.value();

            String userNameReason = Validation.rejectionReason(userName, Validation.InputType.USERNAME);
            if(userNameReason != null){
                System.err.println("Incorrect username (" + userNameReason + ") please try again.");
                step = 0;
                continue;
            }
            String passwordReason = Validation.rejectionReason(password, Validation.InputType.PASSWORD);
            if(passwordReason != null){
                System.err.println("Incorrect password (" + passwordReason + ") please try again.");
                step = 0;
                continue;
            }

            if (accounts.signIn(userName, result.value())) {
                System.out.println("Signed in as " + accounts.getCurrentUserName() + ".");
                return true;
            }
            System.err.println("Incorrect username or password. Please try again.");
            step = 0;
        }
    }

    /**
     * Prompts for one step while enforcing account-creation format rules,
     * while still opening navigation options on a blank entry
     *
     * @param scanner the shared console scanner
     * @param prompt the prompt to display
     * @param trimInput whether surrounding spaces should be trimmed
     * @param canGoBack whether going back a step is offered
     * @return the entered value, or the navigation choice selected instead
     * @author Asher Malik
     */

    private static StepResult readUnvalidatedStep(Scanner scanner, String prompt, boolean trimInput, boolean canGoBack){
        while(true){
            System.out.println(prompt + OPTIONS_HINT);
            if(!scanner.hasNextLine()){
                return StepResult.of(Action.EXIT);
            }

            String input = scanner.nextLine();
            if(input.isBlank()){
                Action action = chooseNavigation(scanner, canGoBack);
                if(action == null){
                    continue;
                }
                return StepResult.of(action);
            }

            return StepResult.of(trimInput ? input.trim() : input);

        }
    }

    /**
     * Walks the user through resetting a forgotten password: username,
     * secret answer, then new password. An unknown username asks for the
     * username again. The secret answer is checked as soon as it is entered,
     * and an incorrect answer is asked for again before any new password is
     * requested. A blank entry at any step opens the navigation options.
     *
     * @param scanner the shared console scanner
     * @param accounts the application's Accounts module
     * @return false if console input ended, true otherwise
     * @author Emmay Alam
     * @author Sam Strugger
     */
    private static boolean resetPassword(Scanner scanner, Accounts accounts) {
        String userName = null;
        String secretQuestion = null;
        String secretAnswer = null;
        int step = 0;

        while (true) {
            StepResult result;
            switch (step) {
                case 0:
                    result = readStep(scanner, "Username", Validation.InputType.USERNAME, USERNAME_ERROR, false);
                    break;
                case 1:
                    System.out.println("Secret question: " + secretQuestion);
                    System.out.println(ANSWER_HINT);
                    result = readStep(scanner, "Secret answer", Validation.InputType.TEXT, TEXT_ERROR, true);
                    break;
                default:
                    System.out.println(NEW_PASSWORD_REQUIREMENTS);
                    result = readStep(scanner, "New password", Validation.InputType.PASSWORD, PASSWORD_ERROR, true);
                    break;
            }

            if (result.action() == Action.EXIT) {
                return false;
            }
            if (result.action() == Action.MENU) {
                return true;
            }
            if (result.action() == Action.BACK) {
                step--;
                continue;
            }

            switch (step) {
                case 0:
                    secretQuestion = accounts.getSecretQuestion(result.value());
                    if (secretQuestion == null) {
                        System.err.println(NO_ACCOUNT_ERROR);
                        continue;
                    }
                    userName = result.value();
                    break;
                case 1:
                    Accounts.AccountOperationResult answerResult = accounts.checkSecretAnswer(userName, result.value());
                    if (answerResult == Accounts.AccountOperationResult.WRONG_SECRET_ANSWER) {
                        System.err.println(WRONG_ANSWER_ERROR);
                        continue;
                    }
                    if (answerResult == Accounts.AccountOperationResult.USER_NOT_FOUND) {
                        System.err.println(NO_ACCOUNT_ERROR);
                        step = 0;
                        continue;
                    }
                    if (answerResult == Accounts.AccountOperationResult.DIFFERENT_USER_SIGNED_IN) {
                        System.err.println(DIFFERENT_USER_ERROR);
                        return true;
                    }
                    secretAnswer = result.value();
                    break;
                default:
                    Accounts.AccountOperationResult passwordResult = accounts.changePassword(userName, secretAnswer, result.value());
                    if (passwordResult == Accounts.AccountOperationResult.SUCCESS){
                        System.out.println("Password reset. You can now sign in.");
                        return true;
                    }
                    if (passwordResult == Accounts.AccountOperationResult.SAME_AS_OLD_PASSWORD){
                        System.err.println("Choose a password different from your current password.");
                        continue;
                    }
                    if (passwordResult == Accounts.AccountOperationResult.WRONG_SECRET_ANSWER){
                        System.err.println(WRONG_ANSWER_ERROR);
                        step = 1;
                        continue;
                    }
                    if (passwordResult == Accounts.AccountOperationResult.USER_NOT_FOUND){
                        System.err.println(NO_ACCOUNT_ERROR);
                        step = 0;
                        continue;
                    }
                    System.err.println(DIFFERENT_USER_ERROR);
                    return true;
            }
            step++;
        }
    }

    /**
     * Walks the user through creating an account one step at a time:
     * username, password, secret question, then secret answer.
     * A username is refused if another account has it, or if saved budget
     * data from an earlier account is still kept under that name.
     * A blank entry at any step opens the navigation options.
     *
     * @param scanner the shared console scanner
     * @param accounts the application's Accounts module
     * @return false if console input ended, true otherwise
     * @author Emmay Alam
     * @author Sam Strugger
     */
    private static boolean createAccount(Scanner scanner, Accounts accounts) {
        System.out.println(USERNAME_REQUIREMENTS);

        String userName = null;
        String password = null;
        String secretQuestion = null;
        int step = 0;

        while (true) {
            StepResult result;
            switch (step) {
                case 0:
                    result = readStep(scanner, "Choose a username", Validation.InputType.USERNAME, USERNAME_ERROR, false);
                    break;
                case 1:
                    System.out.println(PASSWORD_ERROR);
                    result = readStep(scanner, "Choose a password", Validation.InputType.PASSWORD, PASSWORD_ERROR, true);
                    break;
                case 2:
                    result = chooseSecretQuestion(scanner);
                    break;
                default:
                    result = readStep(scanner, "Secret answer", Validation.InputType.TEXT, TEXT_ERROR, true);
                    break;
            }

            if (result.action() == Action.EXIT) {
                return false;
            }
            if (result.action() == Action.MENU) {
                return true;
            }
            if (result.action() == Action.BACK) {
                step--;
                continue;
            }

            switch (step) {
                case 0:
                    if (accounts.userExists(result.value())) {
                        System.err.println(USERNAME_TAKEN_ERROR);
                        continue;
                    }
                    if (Files.exists(dataDirectory(result.value()))) {
                        System.err.println(USERNAME_UNAVAILABLE_ERROR);
                        continue;
                    }
                    userName = result.value();
                    break;
                case 1:
                    password = result.value();
                    break;
                case 2:
                    secretQuestion = result.value();
                    break;
                default:
                    if (accounts.registerUser(userName, password, secretQuestion, result.value())) {
                        System.out.println("Account created. You can now sign in.");
                        return true;
                    }
                    System.err.println(USERNAME_TAKEN_ERROR);
                    step = 0;
                    continue;
            }
            step++;
        }
    }

    /**
     * Lets the user pick a preset secret question or write their own.
     * A blank entry opens the navigation options. Going back from the
     * custom question prompt returns to the question list.
     *
     * @param scanner the shared console scanner
     * @return the chosen or custom question, or the navigation choice made instead
     * @author Emmay Alam
     */
    static StepResult chooseSecretQuestion(Scanner scanner) {
        int customOption = SECRET_QUESTIONS.length + 1;

        while (true) {
            System.out.println("Choose a secret question:");
            for (int i = 0; i < SECRET_QUESTIONS.length; i++) {
                System.out.println((i + 1) + ". " + SECRET_QUESTIONS[i]);
            }
            System.out.println(customOption + ". Write my own question");
            System.out.print("Enter your selection" + OPTIONS_HINT);

            if (!scanner.hasNextLine()) {
                return StepResult.of(Action.EXIT);
            }

            String input = scanner.nextLine();
            if (input.isBlank()) {
                Action action = chooseNavigation(scanner, true);
                if (action == null) {
                    continue;
                }
                return StepResult.of(action);
            }

            if (!Validation.inputValidate(input, Validation.InputType.MENU_CHOICE, 1, customOption)) {
                System.err.println("Please enter a number between 1 and " + customOption + ".");
                continue;
            }

            int selection = Integer.parseInt(input.trim());
            if (selection < customOption) {
                return StepResult.of(SECRET_QUESTIONS[selection - 1]);
            }

            System.out.println("Secret questions must be 1 to 100 characters without commas or double quotes.");
            StepResult custom = readStep(scanner, "Secret question", Validation.InputType.TEXT, TEXT_ERROR, true);
            if (custom.action() == Action.BACK) {
                continue;
            }
            return custom;
        }
    }

    /**
     * Prompts for one step until the user enters a valid value, chooses a
     * navigation option, or console input ends. A blank entry opens the
     * navigation options. Passwords are kept exactly as entered; other
     * entries are trimmed.
     *
     * @param scanner the shared console scanner
     * @param prompt the prompt to display, without the trailing colon
     * @param type the kind of input to validate
     * @param errorMessage the message to display for invalid input
     * @param canGoBack whether "Go back a step" is offered
     * @return the entered value, or the navigation choice made instead
     * @author Emmay Alam
     */
    static StepResult readStep(Scanner scanner, String prompt, Validation.InputType type, String errorMessage, boolean canGoBack) {
        while (true) {
            System.out.print(prompt + OPTIONS_HINT);
            if (!scanner.hasNextLine()) {
                return StepResult.of(Action.EXIT);
            }

            String input = scanner.nextLine();

            if (input.isBlank()) {
                Action action = chooseNavigation(scanner, canGoBack);
                if (action == null) {
                    continue;
                }
                return StepResult.of(action);
            }

            if (Validation.inputValidate(input, type, 0, 0)) {
                if (type == Validation.InputType.PASSWORD) {
                    return StepResult.of(input);
                }
                return StepResult.of(input.trim());
            }
            System.err.println(errorMessage);
        }
    }

    /**
     * Shows the navigation options after a blank entry: continue with the
     * current step, return to the menu, or go back a step.
     *
     * @param scanner the shared console scanner
     * @param canGoBack whether "Go back a step" is offered
     * @return MENU, BACK, or EXIT if console input ends; null to stay on the current step
     * @author Emmay Alam
     */
    private static Action chooseNavigation(Scanner scanner, boolean canGoBack) {
        int optionCount = canGoBack ? 3 : 2;

        while (true) {
            System.out.println();
            System.out.println("1. Continue");
            System.out.println("2. Return to menu");
            if (canGoBack) {
                System.out.println("3. Go back a step");
            }
            System.out.print("Enter your selection: ");

            if (!scanner.hasNextLine()) {
                return Action.EXIT;
            }

            String input = scanner.nextLine().trim();
            if (!Validation.inputValidate(input, Validation.InputType.MENU_CHOICE, 1, optionCount)) {
                System.err.println("Please enter a number between 1 and " + optionCount + ".");
                continue;
            }

            switch (Integer.parseInt(input)) {
                case 1:
                    return null;
                case 2:
                    return Action.MENU;
                default:
                    return Action.BACK;
            }
        }
    }
}
