import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Map;
import java.util.HashMap;
import java.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;


/**
 * Takes care of user accounts for the PFM: creating an account, signing in,
 * signing out, changing a password, and deleting an account.
 *
 * Passwords and secret answers are never saved as plain text. They are
 * hashed first with hashPassword(). All accounts are saved in the file
 * users.csv so they are still there next time the program runs.
 *
 * @author Ousseynou Diop
 * @author Michael Lee
 * @author Wasif Ahmed
 * @bug Fixed crash on startup when users.csv exists (Issue #29)
 * @bug Fixed logic flaw where new password could be identical to the old password (Issue #40)
 */

public class Accounts {

    /**
     * The possible results of trying to change a password, so the caller
     * can tell the user exactly why a change failed.
     *
     * @author Ousseynou Diop
     */
    public enum PasswordChangeResult {
        /** The password was changed and saved. */
        SUCCESS,
        /** No account exists with that user name. */
        USER_NOT_FOUND,
        /** Nobody is signed in (signed-in password change only). */
        NOT_SIGNED_IN,
        /** A different user is signed in than the account being reset. */
        DIFFERENT_USER_SIGNED_IN,
        /** The current password typed was wrong (signed-in password change). */
        WRONG_PASSWORD,
        /** The secret answer typed was wrong (forgot-password reset). */
        WRONG_SECRET_ANSWER,
        /** The new password is the same as the old one (bug #40). */
        SAME_AS_OLD_PASSWORD
    }

    /**
     * The possible results of trying to change the account's username, so the caller
     * can tell the user exactly why a change failed.
     *
     * @author Wasif Ahmed
     */
    public enum UsernameChangeResult 
    {
        /** The username was changed and saved. */
        SUCCESS,
        /** Nobody is signed in */
        NOT_SIGNED_IN, 
        /** The current password typed was wrong */
        WRONG_PASSWORD, 
        /** The new username does not follow the standard convention */
        INVALID_USERNAME,
        /** The new username is the same as the old one */
        SAME_AS_OLD_USERNAME, 
        /** Another account already uses the username */
        USERNAME_TAKEN
    }

    /** Name of the file where all user accounts are saved. */
    public static final String USERS_FILE_NAME = "users.csv";

    /** Where the users file is located. */
    private final String usersFilePath;

    /** All saved accounts, looked up by user name. */
    private final Map<String, UserAccount> users;

    /** The user who is signed in right now, or null if nobody is. */
    private UserAccount currentUser;

    /**
     * Creates the Accounts module and loads existing user accounts from the
     * specified file path if it exists.
     *
     * @param usersFilePath where the users file is located
     * @author Ousseynou Diop
     * @author Michael Lee
     */
    public Accounts(String usersFilePath) 
    {
        this.usersFilePath = usersFilePath;
        this.users = new HashMap<>(); // Creates empty account collection for now
        this.users.putAll(loadUsers()); // Fill hashmap with loaded values from a csv
    }

    /**
     * Signs a user in if the user name and password are correct.
     *
     * @param userName      the user name typed by the user
     * @param password      the password typed by the user
     * @return              true if the sign in worked, false if the user name or
     *                      password is wrong
     * @author Ousseynou Diop
     * @author Michael Lee
     */
    public boolean signIn(String userName, String password) {
        if (userName == null || password == null) {
            return false;
        }

        UserAccount account = users.get(userName);

        if (account == null) {
            return false;
        }

        String enteredHash = hashPassword(password, account.salt());

        if (!enteredHash.equals(account.passwordHash())) {
            return false;
        }

        currentUser = account;
        return true;
    }

    /**
     * Signs out the current user.
     *
     * @author Ousseynou Diop
     * @author Michael Lee
     */
    public void signOut() {
        currentUser = null;
    }

    /**
     * Checks if someone is signed in.
     *
     * @return true if a user is signed in, false otherwise
     * @author Ousseynou Diop
     * @author Michael Lee
     */
    public boolean isSignedIn() {
        return currentUser != null;
    }

    /**
     * Gets the username of the person who is signed in.
     *
     * @return the current username, or null if nobody is signed in
     * @author Ousseynou Diop
     * @author Michael Lee
     */
    public String getCurrentUserName() {
        if (currentUser == null) {
            return null;
        }

        return currentUser.userName();
    }

    /**
     * Creates a new account and saves it. The password and secret answer
     * are hashed before saving.
     *
     * @param userName       the new user name
     * @param password       the new password
     * @param secretQuestion the secret question the user picked
     * @param secretAnswer   the answer to the secret question
     * @return true if the account was created, false if the user name is already taken
     * @author Ousseynou Diop
     * @author Wasif Ahmed
     * @author Michael Lee
     */
    public boolean registerUser(String userName, String password, String secretQuestion, String secretAnswer) 
    {
        if (userExists(userName)) return false;

        String salt = generateSalt(); 
        String passwordHash = hashPassword(password, salt);
        String secretHash = hashPassword(secretAnswer.trim().toLowerCase(), salt);

        UserAccount account = new UserAccount(userName, salt, passwordHash, secretQuestion, secretHash);
        users.put(userName, account);

        saveUsers();
        return true;
    }

    /**
     * Checks if a user name is already taken.
     *
     * @param userName      the user name to check
     * @return              true if an account with this user name exists, false otherwise
     * @author Ousseynou Diop
     * @author Michael Lee
     */
    public boolean userExists(String userName) {
        return users.containsKey(userName);
    }

    /**
     * Changes the username of the account, the user must type their password first
     * 
     * @param currentPassword   the user's current password
     * @param newUserName       the new username
     * @return                  SUCCESS if the username was changed, otherwise the reason it failed:
     *                          NOT_SIGNED_IN, WRONG_PASSWORD or SAME_AS_OLD_USERNAME
     * @author Wasif Ahmed
     */
    public UsernameChangeResult changeUsername(String currentPassword, String newUserName)
    {
        if (currentUser == null) return UsernameChangeResult.NOT_SIGNED_IN;

        String currHash = hashPassword(currentPassword, currentUser.salt());
        if (!currHash.equals(currentUser.passwordHash())) return UsernameChangeResult.WRONG_PASSWORD;

        if (newUserName == null || !newUserName.matches("[A-Za-z0-9_.]{3,20}")) return UsernameChangeResult.INVALID_USERNAME;
        if (newUserName.equals(currentUser.userName())) return UsernameChangeResult.SAME_AS_OLD_USERNAME;
        if (userExists(newUserName)) return UsernameChangeResult.USERNAME_TAKEN;

        UserAccount previous = currentUser;
        UserAccount updated = new UserAccount(newUserName, previous.salt(), previous.passwordHash(), previous.secretQuestion(), previous.secretAnswerHash());

        users.remove(previous.userName());
        users.put(updated.userName(), updated);

        try 
        {
            saveUsers();
        } 
        catch (UncheckedIOException e) 
        {
            users.remove(updated.userName());
            users.put(previous.userName(), previous);
            throw e;
        }

        currentUser = updated;
        return UsernameChangeResult.SUCCESS;
    }

    /**
     * Changes the password of the signed in user. The user must type their
     * current password first.
     *
     * @param currentPassword       the user's current password
     * @param newPassword           the new password
     * @return                      SUCCESS if the password was changed, otherwise the reason it failed:
     *                              NOT_SIGNED_IN, WRONG_PASSWORD or SAME_AS_OLD_PASSWORD
     * @author Ousseynou Diop
     * @author Michael Lee
     * @author Wasif Ahmed
     * @bug 40 New password could be identical to the old password. Fixed by Ousseynou Diop.
     */
    public PasswordChangeResult changePassword(String currentPassword, String newPassword) 
    {
        if (currentUser == null) return PasswordChangeResult.NOT_SIGNED_IN;

        String currHash = hashPassword(currentPassword, currentUser.salt());
        if (!currHash.equals(currentUser.passwordHash())) return PasswordChangeResult.WRONG_PASSWORD;

        String newHash = hashPassword(newPassword, currentUser.salt());
        if (newHash.equals(currentUser.passwordHash())) return PasswordChangeResult.SAME_AS_OLD_PASSWORD; // Bug #40: new password must be different
        UserAccount updatedAccount = new UserAccount(currentUser.userName(), currentUser.salt(), newHash, currentUser.secretQuestion(), currentUser.secretAnswerHash());

        users.put(updatedAccount.userName(), updatedAccount);
        currentUser = updatedAccount;

        saveUsers();
        return PasswordChangeResult.SUCCESS;
    }


    /**
     * Changes the password of a user who forgot it. The user must answer
     * their secret question correctly. The user does not need to be signed in.
     *
     * @param userName     the user name of the account
     * @param secretAnswer the answer to the secret question
     * @param newPassword  the new password
     * @return             SUCCESS if the password was changed, otherwise the reason it failed:
     *                     USER_NOT_FOUND, DIFFERENT_USER_SIGNED_IN, WRONG_SECRET_ANSWER
     *                     or SAME_AS_OLD_PASSWORD
     * @author Ousseynou Diop
     * @author Michael Lee
     * @author Wasif Ahmed
     * @bug 40 New password during reset could be identical to the old password. Fixed by Ousseynou Diop.
     */
    public PasswordChangeResult changePassword(String userName, String secretAnswer, String newPassword) 
    {
        UserAccount unsignedAccount = users.get(userName);
        if (unsignedAccount == null) return PasswordChangeResult.USER_NOT_FOUND;
        if (currentUser != null && !currentUser.userName().equals(userName)) return PasswordChangeResult.DIFFERENT_USER_SIGNED_IN;

        String currHash = hashPassword(secretAnswer.trim().toLowerCase(), unsignedAccount.salt());
        if (!currHash.equals(unsignedAccount.secretAnswerHash())) return PasswordChangeResult.WRONG_SECRET_ANSWER;

        String newHash = hashPassword(newPassword, unsignedAccount.salt());
        if (newHash.equals(unsignedAccount.passwordHash())) return PasswordChangeResult.SAME_AS_OLD_PASSWORD; // Bug #40: new password must be different
        UserAccount updatedAccount = new UserAccount(unsignedAccount.userName(), unsignedAccount.salt(), newHash, unsignedAccount.secretQuestion(), unsignedAccount.secretAnswerHash());

        users.put(updatedAccount.userName(), updatedAccount);

        if (currentUser != null) currentUser = updatedAccount;

        saveUsers();
        return PasswordChangeResult.SUCCESS;    
    }

    /**
     * Changes the signed-in user's security question and answer.
     *
     * @param currentPassword the current password for verification
     * @param newQuestion the new security question
     * @param newAnswer the new security answer
     * @return true if updated; false if signed out, the password
     * is incorrect, or the new question or answer is invalid
     * @throws UncheckedIOException if saving fails
     * @author Michael Lee
     * @author Wasif Ahmed
     */
    public boolean changeSecretQuestion(String currentPassword, String newQuestion, String newAnswer) 
    {
        if (currentUser == null || currentPassword == null) return false;
        if (newQuestion == null || newQuestion.isBlank() || newAnswer == null || newAnswer.isBlank()) return false;
        if (newQuestion.contains("\n") || newQuestion.contains("\r") || newAnswer.contains("\n") || newAnswer.contains("\r")) return false;

        String enteredHash = hashPassword(currentPassword, currentUser.salt());
        
        if (!enteredHash.equals(currentUser.passwordHash())) return false;
        
        String answerHash = hashPassword(newAnswer.trim().toLowerCase(), currentUser.salt());
        
        UserAccount previous = currentUser;
        UserAccount updated = new UserAccount(previous.userName(), previous.salt(), previous.passwordHash(), newQuestion, answerHash);
        
        users.put(updated.userName(), updated);
        try 
        {
            saveUsers();
        } 
        catch (UncheckedIOException e) 
        {
            users.put(previous.userName(), previous);
            throw e;
        }

        currentUser = updated;
        return true;
    }
    
    /**
     * Gets the secret question of an account, so it can be shown to a user
     * who forgot their password.
     *
     * @param userName      the user name of the account
     * @return              the secret question, or null if the user name does not exist
     * @author Ousseynou Diop
     * @author Michael Lee
     * @author Wasif Ahmed
     */
    public String getSecretQuestion(String userName) 
    {
        UserAccount account = users.get(userName);
        if (account == null) return null;

        return account.secretQuestion();
    }

    /**
     * Deletes the signed-in user's account and all of their saved budget
     * data, then signs them out. The user must type their password to
     * confirm.
     *
     * @param password      the user's password
     * @return              true if the account was deleted, false if the password is wrong
     * @author Ousseynou Diop
     * @author Wasif Ahmed
     */
    public boolean deleteUser(String password) 
    {
        if (currentUser == null) return false;

        String currHash = hashPassword(password, currentUser.salt());
        if (!currHash.equals(currentUser.passwordHash())) return false;

        users.remove(currentUser.userName());
        saveUsers();
        signOut();

        return true;
    }

    /**
     * Hashes a password or secret answer so it is not saved as plain text.
     * The same text and salt always give the same result.
     *
     * @param plainText     the password or answer to hash
     * @param salt          a random value saved with the user's account
     * @return              the hashed text
     * @throws IllegalStateException if SHA-256 is not available
     * @author Ousseynou Diop
     * @author Wasif Ahmed
     */
    public static String hashPassword(String plainText, String salt) 
    {
        try 
        {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String combined = plainText + salt;
            byte[] hashBytes = digest.digest(combined.getBytes(StandardCharsets.UTF_8));
        
            return Base64.getEncoder().encodeToString(hashBytes);
        } 
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException("Error: SHA-256 may not be available");
        }
    }

    /**
     * Generates a new random salt for hashing passords and secredt answers
     * so identical inputs do not produce indentical hashes.
     *
     * @return a random salt
     * @author Ousseynou Diop
     * @author Wasif Ahmed
     */
    private static String generateSalt() {
        byte[] salt = new byte[16];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt); //fills the salt array with random bytes due to two accounts potentially having same passwords

        return Base64.getEncoder().encodeToString(salt); //returns the bytes converted into string
    }

    /**
     * Reads all accounts from the users file.
     *
     * @return all the saved accounts, looked up by user name
     * @throws UncheckedIOException if reading the users file fails
     * @author Ousseynou Diop
     * @author Wasif Ahmed
     */
    private Map<String, UserAccount> loadUsers() 
    {
        Map<String, UserAccount> loaded = new HashMap<>();
        Path path = Paths.get(usersFilePath);

        if (!Files.exists(path)) return loaded;

        try (BufferedReader reader = Files.newBufferedReader(path))
        {
            String line;
            while ((line = reader.readLine()) != null)
            {
                if (line.isBlank()) continue;
                UserAccount account = UserAccount.fromCsvLine(line);
                loaded.put(account.userName(), account);
            }

        } 
        catch (IOException e) 
        {
            throw new UncheckedIOException("Error: Could not read users file", e);
        }

        return loaded;
    }

    /**
     * Saves all accounts to the users file.
     *
     * @throws UncheckedIOException if writing to the users file fails
     * @author Ousseynou Diop
     * @author Wasif Ahmed
     */
    private void saveUsers() 
    {
        try (BufferedWriter writer = Files.newBufferedWriter(Paths.get(usersFilePath)))
        {
            for (UserAccount account : users.values())
            {
                writer.write(account.toCsvLine());
                writer.newLine();
            }

        } 
        catch (IOException e) 
        {
            throw new UncheckedIOException("Error: Could not save users file", e);
        }
    }
}
