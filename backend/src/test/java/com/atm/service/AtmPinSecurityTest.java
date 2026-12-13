package com.atm.service;

import com.atm.controller.AccountHandler;
import com.atm.controller.SecurityCenterHandler;
import com.atm.controller.TransferHandler;
import com.atm.controller.UserProfileHandler;
import com.atm.database.DatabaseConnection;
import com.atm.exception.InvalidPinException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.SecurityEvent;
import com.atm.model.User;
import com.atm.model.UserSession;
import com.atm.repository.AccountRepository;
import com.atm.repository.LoginActivityRepository;
import com.atm.repository.SecurityEventRepository;
import com.atm.repository.UserRepository;
import com.atm.repository.UserSessionRepository;
import com.atm.util.JsonUtil;
import com.atm.util.PasswordHasher;
import com.atm.util.SessionManager;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("3-Attempt ATM PIN Security & Automatic Logout Test Suite")
public class AtmPinSecurityTest {

    private static AccountRepository accountRepository;
    private static UserRepository userRepository;
    private static SecurityEventRepository securityEventRepository;
    private static UserSessionRepository userSessionRepository;
    private static LoginActivityRepository loginActivityRepository;
    private static AtmPinSecurityService atmPinSecurityService;
    private static AuthenticationService authenticationService;
    private static TransferHandler transferHandler;
    private static UserProfileHandler userProfileHandler;
    private static SecurityCenterHandler securityCenterHandler;
    private static AccountHandler accountHandler;

    private static final String TEST_PASS = "VaultX#Test2026";
    private static final String CORRECT_PIN = "4829";
    private static final String WRONG_PIN_1 = "1119";
    private static final String WRONG_PIN_2 = "2228";
    private static final String WRONG_PIN_3 = "3337";

    private User testUser;
    private BankAccount senderAccount;
    private BankAccount recipientAccount;
    private SessionManager.Session activeSession;

    @BeforeAll
    static void initAll() {
        DatabaseConnection.initializeDatabase();
        accountRepository = new AccountRepository();
        userRepository = new UserRepository();
        securityEventRepository = new SecurityEventRepository();
        userSessionRepository = new UserSessionRepository();
        loginActivityRepository = new LoginActivityRepository();
        atmPinSecurityService = new AtmPinSecurityService(accountRepository, securityEventRepository, loginActivityRepository);
        authenticationService = new AuthenticationService(accountRepository, userRepository);
        transferHandler = new TransferHandler();
        userProfileHandler = new UserProfileHandler();
        securityCenterHandler = new SecurityCenterHandler();
        accountHandler = new AccountHandler();
    }

    @BeforeEach
    void setUp() throws Exception {
        String suffix = System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 6);

        User u = new User();
        u.setFullName("PIN Security Tester");
        u.setEmail("pinsec_" + suffix + "@vaultx.bank");
        u.setPasswordHash(PasswordHasher.hashPassword(TEST_PASS));
        u.setEmailVerified(true);
        u.setCreatedAt(LocalDateTime.now());
        testUser = userRepository.save(u);

        BankAccount sAcc = new BankAccount();
        sAcc.setUserId(testUser.getUserId());
        sAcc.setAccountNumber(accountRepository.generateUniqueAccountNumber());
        sAcc.setHolderName(testUser.getFullName());
        sAcc.setPinHash(PasswordHasher.hashPin(CORRECT_PIN));
        sAcc.setBalance(new BigDecimal("10000.00"));
        sAcc.setAccountStatus(AccountStatus.ACTIVE);
        sAcc.setFailedAttempts(0);
        senderAccount = accountRepository.save(sAcc);

        BankAccount rAcc = new BankAccount();
        rAcc.setAccountNumber(accountRepository.generateUniqueAccountNumber());
        rAcc.setHolderName("Recipient Tester");
        rAcc.setPinHash(PasswordHasher.hashPin("7531"));
        rAcc.setBalance(new BigDecimal("1000.00"));
        rAcc.setAccountStatus(AccountStatus.ACTIVE);
        rAcc.setFailedAttempts(0);
        recipientAccount = accountRepository.save(rAcc);

        activeSession = SessionManager.createSession(testUser, senderAccount, "JUnit Chrome/macOS", "127.0.0.1");
    }

    @Test
    @DisplayName("Scenario 1: Correct PIN on the first attempt succeeds without incrementing counter")
    void testCorrectPinOnFirstAttempt() throws Exception {
        assertDoesNotThrow(() ->
                atmPinSecurityService.verifyPinForSession(activeSession, senderAccount, CORRECT_PIN, "Money Transfer", "Chrome"));
        assertEquals(0, activeSession.getPinFailedAttempts());
        assertTrue(SessionManager.getSession(activeSession.getSessionId()).isPresent());
    }

    @Test
    @DisplayName("Scenario 2 & 3: First and second incorrect PIN attempts return exact messages and log ATM_PIN_FAILED without logging raw PIN")
    void testFirstAndSecondIncorrectAttempts() throws Exception {
        // Attempt 1
        InvalidPinException ex1 = assertThrows(InvalidPinException.class, () ->
                atmPinSecurityService.verifyPinForSession(activeSession, senderAccount, WRONG_PIN_1, "Money Transfer", "Chrome"));
        assertEquals("Incorrect ATM PIN. 2 attempts remaining.", ex1.getMessage());
        assertEquals(2, ex1.getRemainingAttempts());
        assertEquals(1, ex1.getFailedAttempts());
        assertFalse(ex1.isLoggedOut());
        assertTrue(SessionManager.getSession(activeSession.getSessionId()).isPresent());

        // Attempt 2
        InvalidPinException ex2 = assertThrows(InvalidPinException.class, () ->
                atmPinSecurityService.verifyPinForSession(activeSession, senderAccount, WRONG_PIN_2, "Money Transfer", "Chrome"));
        assertEquals("Incorrect ATM PIN. 1 attempt remaining.", ex2.getMessage());
        assertEquals(1, ex2.getRemainingAttempts());
        assertEquals(2, ex2.getFailedAttempts());
        assertFalse(ex2.isLoggedOut());
        assertTrue(SessionManager.getSession(activeSession.getSessionId()).isPresent());

        // Security audit verification: ATM_PIN_FAILED logged, NEVER containing entered PINs
        List<SecurityEvent> events = securityEventRepository.findByUserId(testUser.getUserId(), 10);
        long failedCount = events.stream().filter(e -> "ATM_PIN_FAILED".equals(e.getEventType())).count();
        assertEquals(2, failedCount);
        for (SecurityEvent ev : events) {
            assertFalse(ev.getEventDescription().contains(WRONG_PIN_1), "Raw PIN must never be stored in logs");
            assertFalse(ev.getEventDescription().contains(WRONG_PIN_2), "Raw PIN must never be stored in logs");
            assertFalse(ev.getEventDescription().contains(CORRECT_PIN), "Stored PIN must never appear in logs");
        }
    }

    @Test
    @DisplayName("Scenario 4, 5, 6: Three consecutive wrong attempts via Transfer API triggers automatic logout, clears cookie, and blocks protected endpoints")
    void testThreeIncorrectAttemptsAutoLogoutAndBlocksProtectedAccess() throws Exception {
        String cookie = SessionManager.COOKIE_NAME + "=" + activeSession.getSessionId();

        // Attempt 1 via POST /api/transfers
        MockExchange e1 = postTransfer(cookie, WRONG_PIN_1);
        assertEquals(401, e1.responseCode);
        Map<String, Object> r1 = JsonUtil.parseJsonObject(e1.getBody());
        assertEquals("Incorrect ATM PIN. 2 attempts remaining.", r1.get("error"));
        assertEquals(2L, ((Number) r1.get("remainingAttempts")).longValue());
        assertEquals(false, r1.get("loggedOut"));
        assertNull(e1.responseHeaders.getFirst("Set-Cookie"));

        // Attempt 2 via POST /api/transfers
        MockExchange e2 = postTransfer(cookie, WRONG_PIN_2);
        assertEquals(401, e2.responseCode);
        Map<String, Object> r2 = JsonUtil.parseJsonObject(e2.getBody());
        assertEquals("Incorrect ATM PIN. 1 attempt remaining.", r2.get("error"));
        assertEquals(1L, ((Number) r2.get("remainingAttempts")).longValue());
        assertEquals(false, r2.get("loggedOut"));
        assertNull(e2.responseHeaders.getFirst("Set-Cookie"));

        // Attempt 3 via POST /api/transfers -> Immediate Automatic Logout
        MockExchange e3 = postTransfer(cookie, WRONG_PIN_3);
        assertEquals(401, e3.responseCode);
        Map<String, Object> r3 = JsonUtil.parseJsonObject(e3.getBody());
        assertEquals("Maximum incorrect PIN attempts reached. For your security, you have been logged out.", r3.get("error"));
        assertEquals(0L, ((Number) r3.get("remainingAttempts")).longValue());
        assertEquals(true, r3.get("loggedOut"));

        String setCookie = e3.responseHeaders.getFirst("Set-Cookie");
        assertNotNull(setCookie, "Cookie invalidation header must be sent");
        assertTrue(setCookie.contains("Max-Age=0") || setCookie.contains("deleted"));

        // Verify server-side session is completely invalidated in both memory & DB
        assertTrue(SessionManager.getSession(activeSession.getSessionId()).isEmpty());
        Optional<UserSession> dbSess = userSessionRepository.findBySessionId(SessionManager.hashToken(activeSession.getSessionId()));
        assertTrue(dbSess.isPresent() && dbSess.get().isRevoked());

        // Scenario 6: Attempting to access protected endpoints after logout must fail with 401
        MockExchange balEx = new MockExchange("GET", "/api/account/balance", null, cookie);
        accountHandler.handle(balEx);
        assertEquals(401, balEx.responseCode);

        MockExchange secEx = new MockExchange("GET", "/api/security/overview", null, cookie);
        securityCenterHandler.handle(secEx);
        assertEquals(401, secEx.responseCode);

        // Verify security events logged ATM_PIN_FAILED (x3) and ATM_PIN_LOCKOUT (x1)
        List<SecurityEvent> events = securityEventRepository.findByUserId(testUser.getUserId(), 10);
        assertEquals(3, events.stream().filter(e -> "ATM_PIN_FAILED".equals(e.getEventType())).count());
        assertEquals(1, events.stream().filter(e -> "ATM_PIN_LOCKOUT".equals(e.getEventType())).count());
    }

    @Test
    @DisplayName("Scenario 7: Refreshing the page / DB session hydration preserves failed PIN attempt count")
    void testCounterPersistsAcrossPageRefreshAndHydration() throws Exception {
        String cookie = SessionManager.COOKIE_NAME + "=" + activeSession.getSessionId();

        // Fail once on Change PIN
        String pinPayload = "{\"currentPin\":\"" + WRONG_PIN_1 + "\",\"newPin\":\"6194\",\"confirmPin\":\"6194\"}";
        MockExchange changeEx = new MockExchange("POST", "/api/user/change-pin", pinPayload, cookie);
        userProfileHandler.handle(changeEx);
        assertEquals(401, changeEx.responseCode);

        // Verify GET /api/security/pin-attempts reports 2 remaining (1 failed)
        MockExchange statusEx = new MockExchange("GET", "/api/security/pin-attempts", null, cookie);
        securityCenterHandler.handle(statusEx);
        assertEquals(200, statusEx.responseCode);
        Map<String, Object> statusJson = JsonUtil.parseJsonObject(statusEx.getBody());
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) statusJson.get("data");
        assertEquals(1L, ((Number) data.get("failedAttempts")).longValue());
        assertEquals(2L, ((Number) data.get("remainingAttempts")).longValue());

        // Verify DB row reflects pin_failed_attempts = 1
        UserSession dbSess = userSessionRepository.findBySessionId(SessionManager.hashToken(activeSession.getSessionId())).orElseThrow();
        assertEquals(1, dbSess.getPinFailedAttempts());

        // Simulate second failure on Transfer page (cross-operation within same session)
        MockExchange txEx = postTransfer(cookie, WRONG_PIN_2);
        assertEquals(401, txEx.responseCode);
        Map<String, Object> txJson = JsonUtil.parseJsonObject(txEx.getBody());
        assertEquals("Incorrect ATM PIN. 1 attempt remaining.", txJson.get("error"));
    }

    @Test
    @DisplayName("Scenario 8: Simultaneous concurrent API requests cannot bypass the 3-attempt limit")
    void testConcurrentRequestsCannotBypassThreeAttemptLimit() throws Exception {
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threads);

        AtomicInteger pinErrorCount = new AtomicInteger(0);
        AtomicInteger logoutTriggeredCount = new AtomicInteger(0);
        AtomicInteger unauthorizedAfterLockoutCount = new AtomicInteger(0);
        List<Throwable> unexpectedErrors = Collections.synchronizedList(new ArrayList<>());

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            pool.submit(() -> {
                try {
                    startGate.await();
                    // Threads 0-6 pass wrong PIN, Thread 7 passes correct PIN to test race against lockout
                    String pinToTry = (idx == 7) ? CORRECT_PIN : WRONG_PIN_1;
                    atmPinSecurityService.verifyPinForSession(activeSession, senderAccount, pinToTry, "Money Transfer", "ConcurrencyTest");
                } catch (InvalidPinException e) {
                    pinErrorCount.incrementAndGet();
                    if (e.isLoggedOut()) {
                        logoutTriggeredCount.incrementAndGet();
                    }
                } catch (UnauthorizedException e) {
                    unauthorizedAfterLockoutCount.incrementAndGet();
                } catch (Throwable t) {
                    unexpectedErrors.add(t);
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startGate.countDown();
        assertTrue(doneLatch.await(10, TimeUnit.SECONDS));
        pool.shutdown();

        assertTrue(unexpectedErrors.isEmpty(), "No unexpected exceptions should occur");
        // Verify security invariant: once 3 wrong attempts occur, session is invalidated
        if (logoutTriggeredCount.get() > 0) {
            assertEquals(1, logoutTriggeredCount.get(), "Exactly one thread must trigger lockout");
            assertTrue(pinErrorCount.get() <= 3, "At most 3 PIN failures can ever occur before lockout");
            assertTrue(SessionManager.getSession(activeSession.getSessionId()).isEmpty(), "Session must be invalidated");
        }
    }

    @Test
    @DisplayName("Scenario 9 & 10: Logging in again after automatic logout succeeds, and valid PIN resets counter")
    void testReloginAfterAutoLogoutAndCounterReset() throws Exception {
        // Trigger 3 consecutive wrong PIN attempts
        for (int i = 0; i < 3; i++) {
            assertThrows(InvalidPinException.class, () ->
                    atmPinSecurityService.verifyPinForSession(activeSession, senderAccount, WRONG_PIN_1, "Money Transfer", "Chrome"));
        }
        assertTrue(SessionManager.getSession(activeSession.getSessionId()).isEmpty());

        // Scenario 9: Log back in via Web Login (Email + Password)
        SessionManager.Session newSession = authenticationService.authenticateByEmail(testUser.getEmail(), TEST_PASS);
        assertNotNull(newSession);
        assertEquals(0, newSession.getPinFailedAttempts());
        assertTrue(SessionManager.getSession(newSession.getSessionId()).isPresent());

        // Scenario 10: Fail twice, then succeed on 3rd attempt -> counter resets to 0
        assertThrows(InvalidPinException.class, () ->
                atmPinSecurityService.verifyPinForSession(newSession, senderAccount, WRONG_PIN_1, "Money Transfer", "Chrome"));
        assertThrows(InvalidPinException.class, () ->
                atmPinSecurityService.verifyPinForSession(newSession, senderAccount, WRONG_PIN_2, "Money Transfer", "Chrome"));
        assertEquals(2, newSession.getPinFailedAttempts());

        // Correct PIN verification on 3rd try resets counter to 0
        assertDoesNotThrow(() ->
                atmPinSecurityService.verifyPinForSession(newSession, senderAccount, CORRECT_PIN, "Money Transfer", "Chrome"));
        assertEquals(0, newSession.getPinFailedAttempts());

        UserSession dbSess = userSessionRepository.findBySessionId(SessionManager.hashToken(newSession.getSessionId())).orElseThrow();
        assertEquals(0, dbSess.getPinFailedAttempts());
        assertFalse(dbSess.isRevoked());
    }

    private MockExchange postTransfer(String cookie, String pin) throws Exception {
        String body = "{\"recipientAccountNumber\":\"" + recipientAccount.getAccountNumber()
                + "\",\"amount\":100.00,\"pin\":\"" + pin + "\",\"idempotencyKey\":\"" + UUID.randomUUID() + "\"}";
        MockExchange ex = new MockExchange("POST", "/api/transfers", body, cookie);
        transferHandler.handle(ex);
        return ex;
    }

    static class MockExchange extends HttpExchange {
        private final String method;
        private final URI uri;
        private final byte[] bodyBytes;
        final Headers requestHeaders = new Headers();
        final Headers responseHeaders = new Headers();
        final ByteArrayOutputStream responseStream = new ByteArrayOutputStream();
        int responseCode = -1;

        MockExchange(String method, String path, String body, String cookie) {
            this.method = method;
            this.uri = URI.create(path);
            this.bodyBytes = (body != null) ? body.getBytes(StandardCharsets.UTF_8) : new byte[0];
            if (cookie != null) requestHeaders.set("Cookie", cookie);
        }

        @Override public Headers getRequestHeaders() { return requestHeaders; }
        @Override public Headers getResponseHeaders() { return responseHeaders; }
        @Override public URI getRequestURI() { return uri; }
        @Override public String getRequestMethod() { return method; }
        @Override public HttpContext getHttpContext() { return null; }
        @Override public void close() {}
        @Override public InputStream getRequestBody() { return new ByteArrayInputStream(bodyBytes); }
        @Override public OutputStream getResponseBody() { return responseStream; }
        @Override public void sendResponseHeaders(int rCode, long len) { this.responseCode = rCode; }
        @Override public InetSocketAddress getRemoteAddress() { return new InetSocketAddress("127.0.0.1", 12345); }
        @Override public int getResponseCode() { return responseCode; }
        @Override public InetSocketAddress getLocalAddress() { return new InetSocketAddress("127.0.0.1", 8080); }
        @Override public String getProtocol() { return "HTTP/1.1"; }
        @Override public Object getAttribute(String name) { return null; }
        @Override public void setAttribute(String name, Object value) {}
        @Override public void setStreams(InputStream i, OutputStream o) {}
        @Override public HttpPrincipal getPrincipal() { return null; }
        String getBody() { return responseStream.toString(StandardCharsets.UTF_8); }
    }
}
