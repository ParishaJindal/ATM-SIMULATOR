package com.atm.service;

import com.atm.controller.AccountHandler;
import com.atm.controller.TransferHandler;
import com.atm.database.DatabaseConnection;
import com.atm.exception.InsufficientBalanceException;
import com.atm.exception.InvalidPinException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.SecurityEvent;
import com.atm.model.Transaction;
import com.atm.model.TransferReceipt;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.SecurityEventRepository;
import com.atm.repository.TransactionRepository;
import com.atm.repository.UserRepository;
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
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Transaction ATM PIN Verification Test Suite (Deposit, Withdrawal, Transfer)")
public class TransactionPinVerificationTest {

    private static AccountRepository accountRepository;
    private static UserRepository userRepository;
    private static SecurityEventRepository securityEventRepository;
    private static AccountHandler accountHandler;
    private static TransferHandler transferHandler;
    private static ATMService atmService;
    private static TransferService transferService;

    private static final String CORRECT_PIN = "4829";
    private static final String WRONG_PIN = "9911";

    private User senderUser;
    private BankAccount senderAccount;
    private BankAccount recipientAccount;
    private SessionManager.Session session;

    @BeforeAll
    static void initAll() {
        DatabaseConnection.initializeDatabase();
        accountRepository = new AccountRepository();
        userRepository = new UserRepository();
        securityEventRepository = new SecurityEventRepository();
        accountHandler = new AccountHandler();
        transferHandler = new TransferHandler();
        atmService = new ATMService();
        transferService = new TransferService();
    }

    @BeforeEach
    void setUp() throws Exception {
        String suffix = System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 6);

        User u = new User();
        u.setFullName("Tx PIN Tester");
        u.setEmail("txpin_" + suffix + "@vaultx.bank");
        u.setPasswordHash(PasswordHasher.hashPassword("VaultX#Tx2026"));
        u.setEmailVerified(true);
        u.setCreatedAt(LocalDateTime.now());
        senderUser = userRepository.save(u);

        BankAccount s = new BankAccount();
        s.setUserId(senderUser.getUserId());
        s.setAccountNumber(accountRepository.generateUniqueAccountNumber());
        s.setHolderName(senderUser.getFullName());
        s.setPinHash(PasswordHasher.hashPin(CORRECT_PIN));
        s.setBalance(new BigDecimal("5000.00"));
        s.setAccountStatus(AccountStatus.ACTIVE);
        s.setFailedAttempts(0);
        senderAccount = accountRepository.save(s);

        BankAccount r = new BankAccount();
        r.setAccountNumber(accountRepository.generateUniqueAccountNumber());
        r.setHolderName("Tx PIN Recipient");
        r.setPinHash(PasswordHasher.hashPin("7531"));
        r.setBalance(new BigDecimal("1000.00"));
        r.setAccountStatus(AccountStatus.ACTIVE);
        r.setFailedAttempts(0);
        recipientAccount = accountRepository.save(r);

        session = SessionManager.createSession(senderUser, senderAccount, "JUnit Browser", "127.0.0.1");
    }

    @Test
    @DisplayName("Deposit: Correct PIN succeeds and logs ATM_PIN_VERIFIED without exposing raw PIN")
    void testDepositWithCorrectPinSucceeds() throws Exception {
        MockExchange ex = callAccountEndpoint("POST", "/api/account/deposit",
                JsonUtil.toJson(Map.of("amount", 1500, "pin", CORRECT_PIN, "idempotencyKey", UUID.randomUUID().toString())),
                session.getSessionId());

        assertEquals(200, ex.getStatusCode());
        BankAccount updated = accountRepository.findById(senderAccount.getAccountId()).orElseThrow();
        assertEquals(new BigDecimal("6500.00"), updated.getBalance());

        List<SecurityEvent> events = securityEventRepository.findByUserId(senderUser.getUserId(), 10);
        assertTrue(events.stream().anyMatch(e -> "ATM_PIN_VERIFIED".equals(e.getEventType())));
        assertTrue(events.stream().noneMatch(e -> e.getEventDescription().contains(CORRECT_PIN)));
    }

    @Test
    @DisplayName("Deposit & Withdrawal: Incorrect PIN is rejected, preserves balance, logs ATM_PIN_FAILED, and auto-logouts after 3rd failure")
    void testIncorrectPinAcrossTransactionsTriggersThreeAttemptLockout() throws Exception {
        // Attempt 1 on Deposit
        MockExchange ex1 = callAccountEndpoint("POST", "/api/account/deposit",
                JsonUtil.toJson(Map.of("amount", 500, "pin", WRONG_PIN)), session.getSessionId());
        assertEquals(401, ex1.getStatusCode());
        Map<String, Object> body1 = JsonUtil.fromJson(ex1.getResponseText());
        assertEquals(true, body1.get("pinError"));
        assertEquals(2, ((Number) body1.get("remainingAttempts")).intValue());
        assertEquals(false, body1.get("loggedOut"));

        // Attempt 2 on Withdrawal
        MockExchange ex2 = callAccountEndpoint("POST", "/api/account/withdraw",
                JsonUtil.toJson(Map.of("amount", 500, "pin", WRONG_PIN)), session.getSessionId());
        assertEquals(401, ex2.getStatusCode());
        Map<String, Object> body2 = JsonUtil.fromJson(ex2.getResponseText());
        assertEquals(true, body2.get("pinError"));
        assertEquals(1, ((Number) body2.get("remainingAttempts")).intValue());
        assertEquals(false, body2.get("loggedOut"));

        // Attempt 3 on Transfer
        MockExchange ex3 = callTransferEndpoint("POST", "/api/transfers",
                JsonUtil.toJson(Map.of(
                        "recipientAccountNumber", recipientAccount.getAccountNumber(),
                        "amount", 500,
                        "pin", WRONG_PIN,
                        "idempotencyKey", UUID.randomUUID().toString()
                )), session.getSessionId());
        assertEquals(401, ex3.getStatusCode());
        Map<String, Object> body3 = JsonUtil.fromJson(ex3.getResponseText());
        assertEquals(true, body3.get("loggedOut"));
        assertTrue(SessionManager.getSession(session.getSessionId()).isEmpty());

        // Balance strictly unchanged
        assertEquals(new BigDecimal("5000.00"),
                accountRepository.findById(senderAccount.getAccountId()).orElseThrow().getBalance());

        // Events logged without leaking PIN
        List<SecurityEvent> events = securityEventRepository.findByUserId(senderUser.getUserId(), 15);
        assertEquals(3, events.stream().filter(e -> "ATM_PIN_FAILED".equals(e.getEventType())).count());
        assertEquals(1, events.stream().filter(e -> "ATM_PIN_LOCKOUT".equals(e.getEventType())).count());
        assertTrue(events.stream().noneMatch(e -> e.getEventDescription().contains(WRONG_PIN)));
    }

    @Test
    @DisplayName("Empty PIN rejected with validation error across Deposit, Withdrawal, and Transfer")
    void testEmptyPinRejectedWithoutMutatingBalances() throws Exception {
        MockExchange depEx = callAccountEndpoint("POST", "/api/account/deposit",
                JsonUtil.toJson(Map.of("amount", 1000, "pin", "")), session.getSessionId());
        assertEquals(400, depEx.getStatusCode());

        MockExchange wdEx = callAccountEndpoint("POST", "/api/account/withdraw",
                JsonUtil.toJson(Map.of("amount", 1000, "pin", "   ")), session.getSessionId());
        assertEquals(400, wdEx.getStatusCode());

        MockExchange trEx = callTransferEndpoint("POST", "/api/transfers",
                JsonUtil.toJson(Map.of(
                        "recipientAccountNumber", recipientAccount.getAccountNumber(),
                        "amount", 1000,
                        "pin", ""
                )), session.getSessionId());
        assertEquals(401, trEx.getStatusCode());

        assertEquals(new BigDecimal("5000.00"),
                accountRepository.findById(senderAccount.getAccountId()).orElseThrow().getBalance());
    }

    @Test
    @DisplayName("Repeated Confirm clicks with same idempotencyKey execute Deposit, Withdrawal, and Transfer only once")
    void testDuplicateSubmissionsIdempotentAcrossAllThreeOperations() throws Exception {
        String depKey = "dep-" + UUID.randomUUID();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch start = new CountDownLatch(1);
        List<Transaction> depResults = new ArrayList<>();

        for (int i = 0; i < 4; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    Transaction tx = atmService.deposit(session, senderAccount.getAccountId(),
                            new BigDecimal("1000.00"), CORRECT_PIN, depKey, "Chrome");
                    synchronized (depResults) {
                        depResults.add(tx);
                    }
                } catch (Exception e) {
                    fail(e);
                }
            });
        }
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(4, depResults.size());
        assertEquals(1, depResults.stream().map(Transaction::getReferenceNumber).distinct().count());
        assertEquals(new BigDecimal("6000.00"),
                accountRepository.findById(senderAccount.getAccountId()).orElseThrow().getBalance());

        // Repeated Withdrawal with same key
        String wdKey = "wd-" + UUID.randomUUID();
        Transaction wd1 = atmService.withdraw(session, senderAccount.getAccountId(),
                new BigDecimal("500.00"), CORRECT_PIN, wdKey, "Chrome");
        Transaction wd2 = atmService.withdraw(session, senderAccount.getAccountId(),
                new BigDecimal("500.00"), CORRECT_PIN, wdKey, "Chrome");
        assertEquals(wd1.getReferenceNumber(), wd2.getReferenceNumber());
        assertEquals(new BigDecimal("5500.00"),
                accountRepository.findById(senderAccount.getAccountId()).orElseThrow().getBalance());

        // Repeated Transfer with same key
        String trKey = "tr-" + UUID.randomUUID();
        TransferReceipt tr1 = transferService.executeTransfer(session, senderAccount.getAccountId(), senderUser.getUserId(),
                recipientAccount.getAccountNumber(), new BigDecimal("500.00"), CORRECT_PIN, "Idem", trKey, null, "Chrome");
        TransferReceipt tr2 = transferService.executeTransfer(session, senderAccount.getAccountId(), senderUser.getUserId(),
                recipientAccount.getAccountNumber(), new BigDecimal("500.00"), CORRECT_PIN, "Idem", trKey, null, "Chrome");
        assertEquals(tr1.getReferenceNumber(), tr2.getReferenceNumber());
        assertEquals(new BigDecimal("5000.00"),
                accountRepository.findById(senderAccount.getAccountId()).orElseThrow().getBalance());
        assertEquals(new BigDecimal("1500.00"),
                accountRepository.findById(recipientAccount.getAccountId()).orElseThrow().getBalance());
    }

    @Test
    @DisplayName("Expired or invalid session rejects Deposit, Withdrawal, and Transfer")
    void testInvalidSessionRejectedAcrossAllTransactions() throws Exception {
        SessionManager.invalidate(session.getSessionId());

        MockExchange depEx = callAccountEndpoint("POST", "/api/account/deposit",
                JsonUtil.toJson(Map.of("amount", 500, "pin", CORRECT_PIN)), session.getSessionId());
        assertEquals(401, depEx.getStatusCode());

        MockExchange wdEx = callAccountEndpoint("POST", "/api/account/withdraw",
                JsonUtil.toJson(Map.of("amount", 500, "pin", CORRECT_PIN)), session.getSessionId());
        assertEquals(401, wdEx.getStatusCode());

        MockExchange trEx = callTransferEndpoint("POST", "/api/transfers",
                JsonUtil.toJson(Map.of(
                        "recipientAccountNumber", recipientAccount.getAccountNumber(),
                        "amount", 500,
                        "pin", CORRECT_PIN
                )), session.getSessionId());
        assertEquals(401, trEx.getStatusCode());

        assertEquals(new BigDecimal("5000.00"),
                accountRepository.findById(senderAccount.getAccountId()).orElseThrow().getBalance());
    }

    @Test
    @DisplayName("Insufficient balance rejected even after correct PIN on Withdrawal and Transfer")
    void testInsufficientBalanceRejectedAfterValidPin() throws Exception {
        // First record 1 wrong attempt to verify valid PIN still resets failure counter before insufficient balance rejection
        assertThrows(InvalidPinException.class, () ->
                atmService.withdraw(session, senderAccount.getAccountId(), new BigDecimal("100.00"), WRONG_PIN, null, "Chrome"));
        assertEquals(1, SessionManager.getSession(session.getSessionId()).orElseThrow().getPinFailedAttempts());

        // Valid PIN, excessive withdrawal -> rejected
        assertThrows(InsufficientBalanceException.class, () ->
                atmService.withdraw(session, senderAccount.getAccountId(), new BigDecimal("6000.00"), CORRECT_PIN, null, "Chrome"));
        assertEquals(0, SessionManager.getSession(session.getSessionId()).orElseThrow().getPinFailedAttempts());
        assertEquals(new BigDecimal("5000.00"),
                accountRepository.findById(senderAccount.getAccountId()).orElseThrow().getBalance());

        // Valid PIN, excessive transfer -> rejected (amount <= 50,000 limit, > 5,000 balance)
        assertThrows(InsufficientBalanceException.class, () ->
                transferService.executeTransfer(session, senderAccount.getAccountId(), senderUser.getUserId(),
                        recipientAccount.getAccountNumber(), new BigDecimal("6000.00"), CORRECT_PIN, "Too high", UUID.randomUUID().toString(), null, "Chrome"));
        assertEquals(new BigDecimal("5000.00"),
                accountRepository.findById(senderAccount.getAccountId()).orElseThrow().getBalance());
        assertEquals(new BigDecimal("1000.00"),
                accountRepository.findById(recipientAccount.getAccountId()).orElseThrow().getBalance());
    }

    @Test
    @DisplayName("Failed database operation rolls back balance cleanly after PIN verification")
    void testDatabaseFailureRollsBackBalance() throws Exception {
        TransactionRepository failingTxRepo = new TransactionRepository() {
            @Override
            public Transaction saveWithConnection(Connection conn, Transaction tx) throws SQLException {
                throw new SQLException("Simulated transaction insert failure");
            }
        };
        ATMService failingService = new ATMService(accountRepository, failingTxRepo, null, new AtmPinSecurityService());

        assertThrows(SQLException.class, () ->
                failingService.deposit(session, senderAccount.getAccountId(), new BigDecimal("2500.00"), CORRECT_PIN, "fail-dep", "Chrome"));
        assertEquals(new BigDecimal("5000.00"),
                accountRepository.findById(senderAccount.getAccountId()).orElseThrow().getBalance());

        assertThrows(SQLException.class, () ->
                failingService.withdraw(session, senderAccount.getAccountId(), new BigDecimal("1500.00"), CORRECT_PIN, "fail-wd", "Chrome"));
        assertEquals(new BigDecimal("5000.00"),
                accountRepository.findById(senderAccount.getAccountId()).orElseThrow().getBalance());
    }

    private MockExchange callAccountEndpoint(String method, String path, String body, String token) throws Exception {
        MockExchange ex = new MockExchange(method, path, body, token);
        accountHandler.handle(ex);
        return ex;
    }

    private MockExchange callTransferEndpoint(String method, String path, String body, String token) throws Exception {
        MockExchange ex = new MockExchange(method, path, body, token);
        transferHandler.handle(ex);
        return ex;
    }

    private static class MockExchange extends HttpExchange {
        private final String method;
        private final URI uri;
        private final Headers reqHeaders = new Headers();
        private final Headers resHeaders = new Headers();
        private final ByteArrayInputStream reqBody;
        private final ByteArrayOutputStream resBody = new ByteArrayOutputStream();
        private int statusCode = -1;

        MockExchange(String method, String path, String body, String bearerToken) {
            this.method = method;
            this.uri = URI.create(path);
            this.reqBody = new ByteArrayInputStream((body != null ? body : "").getBytes(StandardCharsets.UTF_8));
            this.reqHeaders.add("Content-Type", "application/json");
            this.reqHeaders.add("User-Agent", "Mozilla/5.0 Chrome/126.0");
            if (bearerToken != null) {
                this.reqHeaders.add("Authorization", "Bearer " + bearerToken);
            }
        }

        @Override public Headers getRequestHeaders() { return reqHeaders; }
        @Override public Headers getResponseHeaders() { return resHeaders; }
        @Override public URI getRequestURI() { return uri; }
        @Override public String getRequestMethod() { return method; }
        @Override public HttpContext getHttpContext() { return null; }
        @Override public void close() {}
        @Override public InputStream getRequestBody() { return reqBody; }
        @Override public OutputStream getResponseBody() { return resBody; }
        @Override public void sendResponseHeaders(int rCode, long responseLength) { this.statusCode = rCode; }
        @Override public InetSocketAddress getRemoteAddress() { return new InetSocketAddress("127.0.0.1", 8080); }
        @Override public int getResponseCode() { return statusCode; }
        @Override public InetSocketAddress getLocalAddress() { return new InetSocketAddress("127.0.0.1", 8080); }
        @Override public String getProtocol() { return "HTTP/1.1"; }
        @Override public Object getAttribute(String name) { return null; }
        @Override public void setAttribute(String name, Object value) {}
        @Override public void setStreams(InputStream i, OutputStream o) {}
        @Override public HttpPrincipal getPrincipal() { return null; }

        int getStatusCode() { return statusCode; }
        String getResponseText() { return resBody.toString(StandardCharsets.UTF_8); }
    }
}
