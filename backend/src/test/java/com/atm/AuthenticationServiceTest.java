package com.atm;

import com.atm.database.DatabaseConnection;
import com.atm.exception.AccountLockedException;
import com.atm.exception.InvalidPinException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.repository.AccountRepository;
import com.atm.service.AuthenticationService;
import com.atm.util.PasswordHasher;
import com.atm.util.SessionManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Authentication Service Unit Tests")
public class AuthenticationServiceTest {

    private static AccountRepository accountRepository;
    private static AuthenticationService authService;
    private static final String TEST_ACC = "888111222333";
    private static final String TEST_PIN = "5678";

    @BeforeAll
    public static void setupDatabase() {
        DatabaseConnection.initializeDatabase();
        accountRepository = new AccountRepository();
        authService = new AuthenticationService(accountRepository);
    }

    @BeforeEach
    public void prepareTestAccount() throws Exception {
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM transactions WHERE account_id IN (SELECT account_id FROM accounts WHERE account_number = '" + TEST_ACC + "')");
            stmt.executeUpdate("DELETE FROM accounts WHERE account_number = '" + TEST_ACC + "'");
        }

        String pinHash = PasswordHasher.hashPin(TEST_PIN);
        BankAccount account = new BankAccount(null, TEST_ACC, "Auth Test User", pinHash, new BigDecimal("1000.00"));
        accountRepository.save(account);
    }

    @Test
    @DisplayName("1. Successful authentication with correct PIN returns valid session")
    public void testSuccessfulAuthentication() throws Exception {
        SessionManager.Session session = authService.authenticate(TEST_ACC, TEST_PIN);

        assertNotNull(session, "Session should not be null");
        assertNotNull(session.getSessionId(), "Session token must be populated");
        assertEquals(TEST_ACC, session.getAccountNumber());
        assertTrue(SessionManager.getSession(session.getSessionId()).isPresent(), "Session must be active in SessionManager");
    }

    @Test
    @DisplayName("2. Incorrect PIN throws InvalidPinException with remaining attempts")
    public void testIncorrectPinThrowsException() {
        InvalidPinException ex = assertThrows(InvalidPinException.class, () -> {
            authService.authenticate(TEST_ACC, "0000");
        });

        assertEquals(2, ex.getRemainingAttempts(), "First wrong attempt should leave 2 attempts");
    }

    @Test
    @DisplayName("3. Three consecutive failed PIN attempts locks the account")
    public void testThreeFailedAttemptsLocksAccount() {
        // Attempt 1
        assertThrows(InvalidPinException.class, () -> authService.authenticate(TEST_ACC, "0001"));
        // Attempt 2
        assertThrows(InvalidPinException.class, () -> authService.authenticate(TEST_ACC, "0002"));
        // Attempt 3 -> Should throw AccountLockedException
        AccountLockedException lockedEx = assertThrows(AccountLockedException.class, () -> {
            authService.authenticate(TEST_ACC, "0003");
        });

        assertTrue(lockedEx.getMessage().toLowerCase().contains("locked"));

        // Subsequent attempt with right or wrong PIN should now fail with AccountLockedException
        assertThrows(AccountLockedException.class, () -> authService.authenticate(TEST_ACC, TEST_PIN));
    }

    @Test
    @DisplayName("4. Logout successfully invalidates session")
    public void testLogoutInvalidatesSession() throws Exception {
        SessionManager.Session session = authService.authenticate(TEST_ACC, TEST_PIN);
        String token = session.getSessionId();

        assertTrue(SessionManager.getSession(token).isPresent());
        authService.logout(token);
        assertFalse(SessionManager.getSession(token).isPresent(), "Session should be invalidated after logout");
    }
}

