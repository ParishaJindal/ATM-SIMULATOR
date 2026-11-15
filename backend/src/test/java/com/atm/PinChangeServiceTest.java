package com.atm;

import com.atm.database.DatabaseConnection;
import com.atm.exception.AccountLockedException;
import com.atm.exception.AccountNotFoundException;
import com.atm.exception.InvalidPinException;
import com.atm.exception.PinUpdateException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.TransactionRepository;
import com.atm.repository.UserRepository;
import com.atm.service.EmailService;
import com.atm.service.PinChangeService;
import com.atm.util.PasswordHasher;
import com.atm.util.PinValidator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Secure ATM PIN Change Feature Test Suite")
public class PinChangeServiceTest {

    private static AccountRepository accountRepository;
    private static UserRepository userRepository;
    private static TransactionRepository transactionRepository;
    private static EmailService emailService;
    private static PinChangeService pinChangeService;

    private static final String TEST_ACCOUNT_NUM = "999123456789";
    private static final String TEST_EMAIL = "pinchange.test@vaultx.local";
    private static final String INITIAL_PIN = "2846";
    private static final String INITIAL_PASSWORD = "StrongPassword@2026";
    private static final BigDecimal INITIAL_BALANCE = new BigDecimal("2500.50");

    private Long testAccountId;
    private Long testUserId;

    @BeforeAll
    public static void setupSuite() {
        DatabaseConnection.initializeDatabase();
        accountRepository = new AccountRepository();
        userRepository = new UserRepository();
        transactionRepository = new TransactionRepository();
        emailService = new EmailService();
        pinChangeService = new PinChangeService(accountRepository, userRepository, emailService);
    }

    @BeforeEach
    public void setupTestData() throws Exception {
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            // Clean up previous test entries
            stmt.executeUpdate("DELETE FROM transactions WHERE account_id IN (SELECT account_id FROM accounts WHERE account_number = '" + TEST_ACCOUNT_NUM + "')");
            stmt.executeUpdate("DELETE FROM accounts WHERE account_number = '" + TEST_ACCOUNT_NUM + "'");
            stmt.executeUpdate("DELETE FROM users WHERE email = '" + TEST_EMAIL + "'");
        }

        // Create user
        User user = new User(
                null,
                "Pin Test User",
                TEST_EMAIL,
                PasswordHasher.hashPassword(INITIAL_PASSWORD),
                true,
                "+15551234567",
                "100 Bank Street, Suite 500",
                java.time.LocalDateTime.now(),
                java.time.LocalDateTime.now()
        );
        user = userRepository.save(user);
        testUserId = user.getUserId();

        // Create bank account
        BankAccount account = new BankAccount(
                null,
                TEST_ACCOUNT_NUM,
                "Pin Test User",
                PasswordHasher.hashPin(INITIAL_PIN),
                INITIAL_BALANCE
        );
        account.setUserId(testUserId);
        account.setAccountStatus(AccountStatus.ACTIVE);
        account.setFailedAttempts(0);
        account = accountRepository.save(account);
        testAccountId = account.getAccountId();
    }

    @Test
    @DisplayName("Case 1: Successful PIN change with valid current PIN and strong new PIN")
    public void testSuccessfulPinChange() throws Exception {
        String newPin = "7392";
        pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, newPin, newPin);

        Optional<BankAccount> updatedOpt = accountRepository.findById(testAccountId);
        assertTrue(updatedOpt.isPresent());
        BankAccount updated = updatedOpt.get();

        // Verify new PIN hash verifies with new PIN
        assertTrue(PasswordHasher.verifyPin(newPin, updated.getPinHash()));
        // Failed attempts reset to 0
        assertEquals(0, updated.getFailedAttempts());
        assertEquals(AccountStatus.ACTIVE, updated.getAccountStatus());
    }

    @Test
    @DisplayName("Case 2: Incorrect current PIN fails with InvalidPinException and increments failed attempts")
    public void testIncorrectCurrentPinIncrementsAttempts() throws Exception {
        assertThrows(InvalidPinException.class, () -> {
            pinChangeService.changePin(testAccountId, testUserId, "9998", "7392", "7392");
        });

        Optional<BankAccount> accOpt = accountRepository.findById(testAccountId);
        assertTrue(accOpt.isPresent());
        assertEquals(1, accOpt.get().getFailedAttempts());
        assertEquals(AccountStatus.ACTIVE, accOpt.get().getAccountStatus());
    }

    @Test
    @DisplayName("Case 3: New PIN and Confirm PIN mismatch rejected with PinUpdateException")
    public void testPinMismatchRejected() {
        PinUpdateException ex = assertThrows(PinUpdateException.class, () -> {
            pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, "7392", "7393");
        });
        assertTrue(ex.getMessage().contains("do not match"));
        assertEquals(400, ex.getStatusCode());
    }

    @Test
    @DisplayName("Case 4: New PIN containing non-numeric characters rejected")
    public void testPinWithNonNumericCharactersRejected() {
        PinUpdateException ex1 = assertThrows(PinUpdateException.class, () -> {
            pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, "73A2", "73A2");
        });
        assertTrue(ex1.getMessage().contains("numeric digits only"));

        PinUpdateException ex2 = assertThrows(PinUpdateException.class, () -> {
            pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, "12@4", "12@4");
        });
        assertTrue(ex2.getMessage().contains("numeric digits only"));
    }

    @Test
    @DisplayName("Case 5: New PIN shorter than 4 digits rejected")
    public void testPinShorterThanFourDigitsRejected() {
        PinUpdateException ex = assertThrows(PinUpdateException.class, () -> {
            pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, "123", "123");
        });
        assertTrue(ex.getMessage().contains("must be exactly 4 digits"));
    }

    @Test
    @DisplayName("Case 6: New PIN longer than 4 digits rejected")
    public void testPinLongerThanFourDigitsRejected() {
        PinUpdateException ex = assertThrows(PinUpdateException.class, () -> {
            pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, "12345", "12345");
        });
        assertTrue(ex.getMessage().contains("must be exactly 4 digits"));
    }

    @Test
    @DisplayName("Case 7: Reusing current PIN as new PIN is rejected")
    public void testReusingCurrentPinRejected() {
        PinUpdateException ex = assertThrows(PinUpdateException.class, () -> {
            pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, INITIAL_PIN, INITIAL_PIN);
        });
        assertTrue(ex.getMessage().contains("cannot be identical"));
    }

    @Test
    @DisplayName("Case 8: Common and predictable PINs rejected (0000, 1111, 1234, 4321, 9999)")
    public void testCommonWeakPinsRejected() {
        String[] weakPins = {"0000", "1111", "2222", "1234", "4321", "9999", "2580", "1212"};
        for (String weak : weakPins) {
            PinUpdateException ex = assertThrows(PinUpdateException.class, () -> {
                pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, weak, weak);
            }, "Weak PIN " + weak + " should have been rejected");
            assertTrue(ex.getMessage().contains("predictable") || ex.getMessage().contains("too simple"));
        }
    }

    @Test
    @DisplayName("Case 9: Unauthenticated request / null account and user ID throws 401")
    public void testUnauthenticatedRequestThrowsUnauthorized() {
        PinUpdateException ex = assertThrows(PinUpdateException.class, () -> {
            pinChangeService.changePin(null, null, INITIAL_PIN, "7392", "7392");
        });
        assertEquals(401, ex.getStatusCode());
    }

    @Test
    @DisplayName("Case 10: Locked account cannot change PIN")
    public void testLockedAccountCannotChangePin() throws Exception {
        accountRepository.updateFailedAttempts(testAccountId, 0, AccountStatus.LOCKED);

        AccountLockedException ex = assertThrows(AccountLockedException.class, () -> {
            pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, "7392", "7392");
        });
        assertTrue(ex.getMessage().contains("LOCKED"));
    }

    @Test
    @DisplayName("Case 11: Lockout triggers automatically after 3 consecutive wrong current PIN attempts")
    public void testLockoutAfterThreeFailedAttempts() throws Exception {
        // Attempt 1
        assertThrows(InvalidPinException.class, () -> {
            pinChangeService.changePin(testAccountId, testUserId, "1112", "7392", "7392");
        });
        assertEquals(1, accountRepository.findById(testAccountId).get().getFailedAttempts());

        // Attempt 2
        assertThrows(InvalidPinException.class, () -> {
            pinChangeService.changePin(testAccountId, testUserId, "1113", "7392", "7392");
        });
        assertEquals(2, accountRepository.findById(testAccountId).get().getFailedAttempts());

        // Attempt 3 -> Should lock account and throw AccountLockedException
        AccountLockedException lockedEx = assertThrows(AccountLockedException.class, () -> {
            pinChangeService.changePin(testAccountId, testUserId, "1114", "7392", "7392");
        });
        assertTrue(lockedEx.getMessage().contains("LOCKED"));

        BankAccount lockedAccount = accountRepository.findById(testAccountId).get();
        assertEquals(AccountStatus.LOCKED, lockedAccount.getAccountStatus());
        assertEquals(3, lockedAccount.getFailedAttempts());
    }

    @Test
    @DisplayName("Case 12: New PIN works after change")
    public void testNewPinWorksAfterChange() throws Exception {
        String newPin = "8361";
        pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, newPin, newPin);

        BankAccount acc = accountRepository.findById(testAccountId).get();
        assertTrue(PasswordHasher.verifyPin(newPin, acc.getPinHash()));
    }

    @Test
    @DisplayName("Case 13: Old PIN no longer works after change")
    public void testOldPinFailsAfterChange() throws Exception {
        String newPin = "8361";
        pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, newPin, newPin);

        BankAccount acc = accountRepository.findById(testAccountId).get();
        assertFalse(PasswordHasher.verifyPin(INITIAL_PIN, acc.getPinHash()));
    }

    @Test
    @DisplayName("Case 14: Existing login password remains untouched in users table")
    public void testWebPasswordRemainsUntouched() throws Exception {
        String newPin = "8361";
        pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, newPin, newPin);

        User user = userRepository.findById(testUserId).get();
        assertTrue(PasswordHasher.verifyPassword(INITIAL_PASSWORD, user.getPasswordHash()));
    }

    @Test
    @DisplayName("Case 15: Account balance remains untouched during PIN change")
    public void testAccountBalanceRemainsUntouched() throws Exception {
        String newPin = "8361";
        pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, newPin, newPin);

        BankAccount acc = accountRepository.findById(testAccountId).get();
        assertEquals(0, INITIAL_BALANCE.compareTo(acc.getBalance()));
    }

    @Test
    @DisplayName("Case 16: Transaction history remains untouched")
    public void testTransactionHistoryRemainsUntouched() throws Exception {
        int initialTxCount = transactionRepository.findByAccountId(testAccountId).size();

        String newPin = "8361";
        pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, newPin, newPin);

        int postTxCount = transactionRepository.findByAccountId(testAccountId).size();
        assertEquals(initialTxCount, postTxCount);
    }

    @Test
    @DisplayName("Case 17: Leading zeros in PIN are preserved without integer truncation (0123, 0089)")
    public void testLeadingZerosPreservedInPin() throws Exception {
        String newPinWithZero = "0478";
        pinChangeService.changePin(testAccountId, testUserId, INITIAL_PIN, newPinWithZero, newPinWithZero);

        BankAccount acc = accountRepository.findById(testAccountId).get();
        assertTrue(PasswordHasher.verifyPin("0478", acc.getPinHash()));
        assertFalse(PasswordHasher.verifyPin("478", acc.getPinHash()));
    }

    @Test
    @DisplayName("Case 18: Non-existent account ID throws AccountNotFoundException")
    public void testNonExistentAccountThrowsNotFound() {
        assertThrows(AccountNotFoundException.class, () -> {
            pinChangeService.changePin(99999999L, null, INITIAL_PIN, "7392", "7392");
        });
    }

    @Test
    @DisplayName("Case 19: PinValidator static methods validate null, empty, format, and common patterns")
    public void testPinValidatorUtility() {
        assertFalse(PinValidator.isValidPin(null));
        assertFalse(PinValidator.isValidPin(""));
        assertFalse(PinValidator.isValidPin("12"));
        assertFalse(PinValidator.isValidPin("12345"));
        assertFalse(PinValidator.isValidPin("12a4"));
        assertTrue(PinValidator.isValidPin("1234"));
        assertTrue(PinValidator.isValidPin("0079"));

        assertTrue(PinValidator.isCommonOrWeakPin("0000"));
        assertTrue(PinValidator.isCommonOrWeakPin("1234"));
        assertTrue(PinValidator.isCommonOrWeakPin("4321"));
        assertFalse(PinValidator.isCommonOrWeakPin("7392"));
        assertFalse(PinValidator.isCommonOrWeakPin("0478"));
    }

    @Test
    @DisplayName("Case 20: Successful PIN change resolves account ID from session user ID when accountId is null")
    public void testResolveAccountIdFromSessionUserId() throws Exception {
        String newPin = "6284";
        // Pass accountId as null, but valid testUserId
        pinChangeService.changePin(null, testUserId, INITIAL_PIN, newPin, newPin);

        BankAccount acc = accountRepository.findById(testAccountId).get();
        assertTrue(PasswordHasher.verifyPin(newPin, acc.getPinHash()));
    }
}
