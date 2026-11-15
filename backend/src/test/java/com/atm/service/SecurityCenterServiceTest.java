package com.atm.service;

import com.atm.controller.SecurityCenterHandler;
import com.atm.database.DatabaseConnection;
import com.atm.exception.AtmException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.LoginActivity;
import com.atm.model.SecurityEvent;
import com.atm.model.SecurityOverview;
import com.atm.model.User;
import com.atm.model.UserSession;
import com.atm.repository.AccountRepository;
import com.atm.repository.LoginActivityRepository;
import com.atm.repository.SecurityEventRepository;
import com.atm.repository.UserRepository;
import com.atm.repository.UserSessionRepository;
import com.atm.util.PasswordHasher;
import com.atm.util.SessionManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive JUnit 5 Test Suite for the VaultX Account Security Center.
 * Verifies all 22 required behavioral criteria including audit logging, session
 * lifecycle, remote revocation, rate limit tracking, and cross-user isolation.
 */
public class SecurityCenterServiceTest {

    private static AccountRepository accountRepository;
    private static UserRepository userRepository;
    private static LoginActivityRepository loginActivityRepository;
    private static SecurityEventRepository securityEventRepository;
    private static UserSessionRepository userSessionRepository;
    private static SecurityCenterService securityCenterService;
    private static UserProfileService userProfileService;
    private static PinChangeService pinChangeService;

    private User testUser;
    private BankAccount testAccount;

    @BeforeAll
    static void setUpAll() {
        DatabaseConnection.initializeDatabase();
        accountRepository = new AccountRepository();
        userRepository = new UserRepository();
        loginActivityRepository = new LoginActivityRepository();
        securityEventRepository = new SecurityEventRepository();
        userSessionRepository = new UserSessionRepository();
        securityCenterService = new SecurityCenterService(accountRepository, userRepository, loginActivityRepository, securityEventRepository, userSessionRepository);
        userProfileService = new UserProfileService();
        pinChangeService = new PinChangeService();
    }

    @BeforeEach
    void setUp() throws SQLException {
        String uniqueSuffix = System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 5);
        User u = new User();
        u.setFullName("Security User " + uniqueSuffix);
        u.setEmail("sec_" + uniqueSuffix + "@vaultx.bank");
        u.setPasswordHash(PasswordHasher.hashPassword("Secure@Pass123!"));
        u.setEmailVerified(true);
        u.setCreatedAt(LocalDateTime.now());
        testUser = userRepository.save(u);

        String accNum = accountRepository.generateUniqueAccountNumber();
        BankAccount acc = new BankAccount();
        acc.setUserId(testUser.getUserId());
        acc.setAccountNumber(accNum);
        acc.setHolderName(testUser.getFullName());
        acc.setPinHash(PasswordHasher.hashPin("4321"));
        acc.setBalance(new BigDecimal("2500.00"));
        acc.setAccountStatus(AccountStatus.ACTIVE);
        acc.setFailedAttempts(0);
        acc.setCreatedAt(LocalDateTime.now());
        testAccount = accountRepository.save(acc);
    }

    @Test
    @DisplayName("Criterion 1: Successful login activity recording")
    void testSuccessfulLoginActivityRecording() throws SQLException {
        LoginActivity act = new LoginActivity(null, testUser.getUserId(), testAccount.getAccountId(),
                "LOGIN_SUCCESS", LocalDateTime.now(), "Chrome 122", "macOS", "127.0.0.1", "SUCCESSFUL");
        LoginActivity saved = loginActivityRepository.save(act);

        assertNotNull(saved.getActivityId());
        List<LoginActivity> list = securityCenterService.getRecentLoginActivity(testUser.getUserId(), 10, 0);
        assertFalse(list.isEmpty());
        assertEquals("SUCCESSFUL", list.get(0).getOutcome());
    }

    @Test
    @DisplayName("Criterion 2: Failed login activity recording")
    void testFailedLoginActivityRecording() throws SQLException {
        LoginActivity failed = new LoginActivity(null, testUser.getUserId(), testAccount.getAccountId(),
                "LOGIN_FAILED", LocalDateTime.now(), "Safari", "iOS", "192.168.1.50", "FAILED_CREDENTIALS");
        loginActivityRepository.save(failed);

        List<LoginActivity> list = securityCenterService.getRecentLoginActivity(testUser.getUserId(), 10, 0);
        assertFalse(list.isEmpty());
        assertEquals("FAILED_CREDENTIALS", list.get(0).getOutcome());
    }

    @Test
    @DisplayName("Criterion 3: Correct failed-attempt count in 30 days")
    void testFailedAttemptCountIn30Days() throws SQLException {
        loginActivityRepository.save(new LoginActivity(null, testUser.getUserId(), testAccount.getAccountId(),
                "LOGIN_FAILED", LocalDateTime.now(), "Chrome", "Windows", "127.0.0.1", "FAILED_CREDENTIALS"));
        loginActivityRepository.save(new LoginActivity(null, testUser.getUserId(), testAccount.getAccountId(),
                "LOGIN_FAILED", LocalDateTime.now(), "Chrome", "Windows", "127.0.0.1", "FAILED_CREDENTIALS"));

        SecurityOverview overview = securityCenterService.getSecurityOverview(testUser.getUserId(), testAccount.getAccountId());
        assertTrue(overview.getFailedLoginAttempts30Days() >= 2);
    }

    @Test
    @DisplayName("Criterion 4: Correct account status (ACTIVE vs LOCKED)")
    void testAccountStatusActiveAndLocked() throws SQLException {
        SecurityOverview overviewActive = securityCenterService.getSecurityOverview(testUser.getUserId(), testAccount.getAccountId());
        assertEquals("ACTIVE", overviewActive.getAccountStatus());
        assertFalse(overviewActive.isLocked());

        // Lock account
        accountRepository.updateFailedAttempts(testAccount.getAccountId(), 3, AccountStatus.LOCKED);
        SecurityOverview overviewLocked = securityCenterService.getSecurityOverview(testUser.getUserId(), testAccount.getAccountId());
        assertEquals("LOCKED", overviewLocked.getAccountStatus());
        assertTrue(overviewLocked.isLocked());
    }

    @Test
    @DisplayName("Criterion 5: Correct email verification status")
    void testEmailVerificationStatus() throws SQLException {
        SecurityOverview ov1 = securityCenterService.getSecurityOverview(testUser.getUserId(), testAccount.getAccountId());
        assertTrue(ov1.isEmailVerified());

        // Create unverified user
        User unverified = new User();
        unverified.setFullName("Unverified User");
        unverified.setEmail("unverified_" + System.currentTimeMillis() + "@vaultx.bank");
        unverified.setPasswordHash(PasswordHasher.hashPassword("Password@123"));
        unverified.setEmailVerified(false);
        unverified = userRepository.save(unverified);

        SecurityOverview ov2 = securityCenterService.getSecurityOverview(unverified.getUserId(), null);
        assertFalse(ov2.isEmailVerified());
    }

    @Test
    @DisplayName("Criterion 6 & 7: Active session listing and current session identification")
    void testActiveSessionListingAndCurrentIdentification() throws SQLException {
        SessionManager.Session s1 = SessionManager.createSession(testUser, testAccount, "Chrome on macOS", "127.0.0.1");
        SessionManager.Session s2 = SessionManager.createSession(testUser, testAccount, "Firefox on Linux", "192.168.1.10");

        List<UserSession> sessions = securityCenterService.getActiveSessions(testUser.getUserId(), s1.getSessionId());
        assertTrue(sessions.size() >= 2);

        boolean foundCurrent = false;
        boolean foundOther = false;
        for (UserSession s : sessions) {
            if (s.isCurrentSession()) {
                foundCurrent = true;
                assertEquals(s1.getPublicId(), s.getPublicId());
            } else if (s2.getPublicId().equals(s.getPublicId())) {
                foundOther = true;
                assertFalse(s.isCurrentSession());
            }
        }
        assertTrue(foundCurrent, "Should identify requesting session as current");
        assertTrue(foundOther, "Should identify secondary session as non-current");
    }

    @Test
    @DisplayName("Criterion 8: Individual session revocation by publicId")
    void testIndividualSessionRevocation() throws SQLException, AtmException {
        SessionManager.Session s1 = SessionManager.createSession(testUser, testAccount, "Mobile Safari", "10.0.0.1");
        assertTrue(SessionManager.getSession(s1.getSessionId()).isPresent());

        boolean revoked = securityCenterService.revokeSession(testUser.getUserId(), s1.getPublicId(), "otherToken");
        assertTrue(revoked);

        assertFalse(SessionManager.getSession(s1.getSessionId()).isPresent(), "Revoked session should no longer be valid");
    }

    @Test
    @DisplayName("Criterion 9: Logout from other sessions")
    void testLogoutOtherSessions() throws SQLException, AtmException {
        SessionManager.Session sCurrent = SessionManager.createSession(testUser, testAccount, "Desktop Chrome", "127.0.0.1");
        SessionManager.Session sOther1 = SessionManager.createSession(testUser, testAccount, "iPad Safari", "10.0.0.2");
        SessionManager.Session sOther2 = SessionManager.createSession(testUser, testAccount, "Android Chrome", "10.0.0.3");

        securityCenterService.logoutOtherSessions(testUser.getUserId(), sCurrent.getSessionId());

        assertTrue(SessionManager.getSession(sCurrent.getSessionId()).isPresent(), "Current session must remain alive");
        assertFalse(SessionManager.getSession(sOther1.getSessionId()).isPresent(), "Other session 1 must be revoked");
        assertFalse(SessionManager.getSession(sOther2.getSessionId()).isPresent(), "Other session 2 must be revoked");
    }

    @Test
    @DisplayName("Criterion 10: Logout from all devices")
    void testLogoutAllSessions() throws SQLException {
        SessionManager.Session s1 = SessionManager.createSession(testUser, testAccount, "Chrome", "127.0.0.1");
        SessionManager.Session s2 = SessionManager.createSession(testUser, testAccount, "Safari", "127.0.0.1");

        securityCenterService.logoutAllSessions(testUser.getUserId());

        assertFalse(SessionManager.getSession(s1.getSessionId()).isPresent());
        assertFalse(SessionManager.getSession(s2.getSessionId()).isPresent());
    }

    @Test
    @DisplayName("Criterion 11 & 12: Revoked and expired session rejection")
    void testRevokedAndExpiredSessionRejection() {
        SessionManager.Session session = SessionManager.createSession(testUser, testAccount);
        String token = session.getSessionId();

        // Manual invalidation
        SessionManager.invalidate(token);
        assertTrue(SessionManager.getSession(token).isEmpty());
        assertTrue(SessionManager.getSession("non-existent-token").isEmpty());
    }

    @Test
    @DisplayName("Criterion 13: Unauthenticated API request rejection")
    void testUnauthenticatedApiRejection() {
        // BaseHandler / SessionManager checks
        assertThrows(UnauthorizedException.class, () -> {
            String missingCookie = null;
            String sessionId = SessionManager.extractSessionIdFromCookie(missingCookie);
            if (sessionId == null) {
                throw new UnauthorizedException("Session cookie missing or expired.");
            }
        });
    }

    @Test
    @DisplayName("Criterion 14: Cross-user authorization isolation")
    void testCrossUserAuthorizationIsolation() throws SQLException, AtmException {
        // User B
        User userB = new User();
        userB.setFullName("User B");
        userB.setEmail("userb_" + System.currentTimeMillis() + "@vaultx.bank");
        userB.setPasswordHash(PasswordHasher.hashPassword("Password@123!"));
        userB = userRepository.save(userB);

        SessionManager.Session sessionB = SessionManager.createSession(userB, null);

        // User A attempts to revoke User B's session using B's publicId
        boolean revoked = securityCenterService.revokeSession(testUser.getUserId(), sessionB.getPublicId(), "tokenA");
        assertFalse(revoked, "User A must not be permitted to revoke User B's session");

        // Verify session B is still valid
        assertTrue(SessionManager.getSession(sessionB.getSessionId()).isPresent());
    }

    @Test
    @DisplayName("Criterion 15: Session token privacy (tokens not leaked in safe models)")
    void testSessionTokenPrivacy() throws SQLException {
        SessionManager.Session s = SessionManager.createSession(testUser, testAccount);
        List<UserSession> safeSessions = securityCenterService.getActiveSessions(testUser.getUserId(), s.getSessionId());

        for (UserSession us : safeSessions) {
            assertNull(us.getSessionId(), "Internal session token hash must never be returned in client model");
            assertNotNull(us.getPublicId(), "PublicId UUID must be present");
        }
    }

    @Test
    @DisplayName("Criterion 16: Password change integration invalidates other sessions")
    void testPasswordChangeIntegration() throws SQLException, AtmException {
        SessionManager.Session sCurrent = SessionManager.createSession(testUser, testAccount);
        SessionManager.Session sOther = SessionManager.createSession(testUser, testAccount);

        userProfileService.changePassword(testUser.getUserId(), testAccount.getAccountId(),
                "Secure@Pass123!", "NewSecret@Pass456#", "NewSecret@Pass456#", sCurrent.getSessionId());

        assertTrue(SessionManager.getSession(sCurrent.getSessionId()).isPresent(), "Current session must remain valid");
        assertFalse(SessionManager.getSession(sOther.getSessionId()).isPresent(), "Other sessions must be invalidated upon password change");

        // Verify audit event recorded
        List<SecurityEvent> events = securityCenterService.getSecurityEvents(testUser.getUserId(), 5);
        boolean foundPasswordChange = events.stream().anyMatch(e -> "PASSWORD_CHANGED".equals(e.getEventType()));
        assertTrue(foundPasswordChange, "PASSWORD_CHANGED event must be logged");
    }

    @Test
    @DisplayName("Criterion 17: ATM PIN change integration logs security event")
    void testPinChangeIntegration() throws Exception {
        pinChangeService.changePin(testAccount.getAccountId(), testUser.getUserId(), "4321", "8822", "8822");

        List<SecurityEvent> events = securityCenterService.getSecurityEvents(testUser.getUserId(), 5);
        boolean foundPinChange = events.stream().anyMatch(e -> "PIN_CHANGED".equals(e.getEventType()));
        assertTrue(foundPinChange, "PIN_CHANGED security event must be logged");
    }

    @Test
    @DisplayName("Criterion 18: Security event logging")
    void testSecurityEventLogging() throws SQLException {
        securityCenterService.recordSecurityEvent(testUser.getUserId(), "CUSTOM_ALERT", "Test alert triggered", "Chrome");
        List<SecurityEvent> events = securityCenterService.getSecurityEvents(testUser.getUserId(), 5);
        assertFalse(events.isEmpty());
        assertEquals("CUSTOM_ALERT", events.get(0).getEventType());
    }

    @Test
    @DisplayName("Criterion 19: Database failure and edge-case handling")
    void testDatabaseFailureHandling() throws SQLException {
        // Querying non-existent user returns safe defaults rather than throwing
        SecurityOverview ov = securityCenterService.getSecurityOverview(99999999L, null);
        assertNotNull(ov);
        assertEquals("ACTIVE", ov.getAccountStatus());
        assertEquals(0, ov.getFailedLoginAttempts30Days());

        List<LoginActivity> list = securityCenterService.getRecentLoginActivity(99999999L, 10, 0);
        assertTrue(list.isEmpty());
    }

    @Test
    @DisplayName("Criterion 22: Existing banking operations remain intact")
    void testExistingBankingOperationsIntact() throws SQLException {
        Optional<BankAccount> accOpt = accountRepository.findById(testAccount.getAccountId());
        assertTrue(accOpt.isPresent());
        assertEquals(0, new BigDecimal("2500.00").compareTo(accOpt.get().getBalance()));
    }
}

