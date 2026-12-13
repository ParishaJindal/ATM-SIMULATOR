package com.atm.service;

import com.atm.controller.AuthHandler;
import com.atm.database.DatabaseConnection;
import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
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
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Login Email Notification Service & Auth Integration Tests")
public class LoginNotificationServiceTest {

    private static AccountRepository accountRepository;
    private static UserRepository userRepository;
    private static AuthenticationService authenticationService;
    private static RegistrationService registrationService;
    private static PasswordResetService passwordResetService;
    private static OtpService otpService;

    private static final String TEST_PASS = "VaultX#Email2026";
    private static final String TEST_PIN = "6284";

    private User testUser;
    private BankAccount testAccount;

    @BeforeAll
    static void initSuite() {
        DatabaseConnection.initializeDatabase();
        accountRepository = new AccountRepository();
        userRepository = new UserRepository();
        authenticationService = new AuthenticationService(accountRepository, userRepository);
        registrationService = new RegistrationService();
        passwordResetService = new PasswordResetService();
        otpService = new OtpService();
    }

    @BeforeEach
    void setUp() throws Exception {
        String suffix = System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 6);
        User u = new User();
        u.setFullName("Email Test User");
        u.setEmail("emailtest_" + suffix + "@vaultx.test");
        u.setPasswordHash(PasswordHasher.hashPassword(TEST_PASS));
        u.setEmailVerified(true);
        testUser = userRepository.save(u);

        BankAccount acc = new BankAccount();
        acc.setUserId(testUser.getUserId());
        acc.setAccountNumber(accountRepository.generateUniqueAccountNumber());
        acc.setHolderName(testUser.getFullName());
        acc.setPinHash(PasswordHasher.hashPin(TEST_PIN));
        acc.setBalance(new BigDecimal("5000.00"));
        testAccount = accountRepository.save(acc);
    }

    @Test
    @DisplayName("1. Missing SMTP configuration is handled honestly without fake success or mock delivery")
    void testMissingSmtpConfigReturnsUnconfiguredAndDoesNotFakeSuccess() {
        EmailService unconfiguredEmailService = new EmailService("", 587, "", "", "", true, true, false);
        assertFalse(unconfiguredEmailService.isConfigured());

        LoginNotificationService notifService = new LoginNotificationService(
                unconfiguredEmailService, userRepository, accountRepository);

        SessionManager.Session session = SessionManager.createSession(testUser, testAccount);
        EmailService.EmailDeliveryResult result = notifService.notifySuccessfulLogin(session);

        assertFalse(result.isSent(), "Must NOT report sent=true when SMTP is unconfigured");
        assertEquals("UNCONFIGURED", result.getStatus());
        assertEquals("Login successful, but email notification could not be sent.", result.getUserMessage());
    }

    @Test
    @DisplayName("2. Failed login attempt does NOT trigger email notification")
    void testFailedLoginDoesNotSendEmail() throws Exception {
        AtomicInteger callCount = new AtomicInteger(0);
        EmailService trackingEmailService = new EmailService("smtp.example.com", 587, "sender@example.com", "dummy-secret", "sender@example.com", true, true, false) {
            @Override
            protected void sendRealEmailMultipart(String toEmail, String subject, String htmlContent, String plainTextContent) {
                callCount.incrementAndGet();
            }
        };

        LoginNotificationService notifService = new LoginNotificationService(trackingEmailService, userRepository, accountRepository);
        AuthHandler handler = new AuthHandler(authenticationService, registrationService, passwordResetService, otpService, accountRepository, notifService);

        String wrongPayload = "{\"email\":\"" + testUser.getEmail() + "\",\"password\":\"WrongPassword!1\"}";
        MockExchange ex = new MockExchange("POST", "/api/auth/login", wrongPayload);
        handler.handle(ex);

        assertEquals(401, ex.responseCode);
        assertEquals(0, callCount.get(), "Failed login must never trigger email delivery");
    }

    @Test
    @DisplayName("3. Single login triggers at most ONE email with registered DB email, exact subject, template, and timestamp")
    void testSuccessfulLoginDispatchesSingleAccurateEmail() throws Exception {
        List<String[]> sentMessages = new ArrayList<>();
        EmailService recordingEmailService = new EmailService("smtp.example.com", 587, "sender@example.com", "dummy-secret", "VaultX <sender@example.com>", true, true, false) {
            @Override
            protected void sendRealEmailMultipart(String toEmail, String subject, String htmlContent, String plainTextContent) {
                sentMessages.add(new String[]{toEmail, subject, htmlContent, plainTextContent});
            }
        };

        LoginNotificationService notifService = new LoginNotificationService(recordingEmailService, userRepository, accountRepository);
        AuthHandler handler = new AuthHandler(authenticationService, registrationService, passwordResetService, otpService, accountRepository, notifService);

        String payload = "{\"email\":\"" + testUser.getEmail() + "\",\"password\":\"" + TEST_PASS + "\"}";
        MockExchange ex = new MockExchange("POST", "/api/auth/login", payload);
        handler.handle(ex);

        assertEquals(200, ex.responseCode);
        assertEquals(1, sentMessages.size(), "Exactly one login email must be dispatched");

        String[] sent = sentMessages.get(0);
        assertEquals(testUser.getEmail().toLowerCase(), sent[0].toLowerCase());
        assertEquals("New Login to Your VaultX Account", sent[1]);

        String html = sent[2];
        String plain = sent[3];
        assertTrue(plain.contains("Hello " + testUser.getFullName() + ","));
        assertTrue(plain.contains("A successful login to your VaultX account was detected."));
        assertTrue(plain.contains("Activity: Successful Login"));
        assertTrue(plain.contains("Your Money. Your Control. Your Vault."));
        assertTrue(plain.contains("This is an automated security notification from VaultX."));

        assertTrue(html.contains("#1E2329") && html.contains("#2B3139") && html.contains("#C18B63"), "Must use Slate & Copper theme");
        assertTrue(html.contains("Hello " + testUser.getFullName() + ","));

        Map<String, Object> resp = JsonUtil.parseJsonObject(ex.getBody());
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) resp.get("data");
        assertEquals(true, data.get("emailNotificationSent"));
        assertEquals("SENT", data.get("emailNotificationStatus"));
        assertEquals("Email notification sent successfully", data.get("emailNotificationMessage"));
        // Verify no SMTP secrets exposed
        assertFalse(ex.getBody().contains("dummy-secret"));
        assertFalse(ex.getBody().contains("smtp.example.com"));
    }

    @Test
    @DisplayName("4. Duplicate notification call for same session is suppressed (at most 1 email per login)")
    void testDuplicateNotificationSuppressedPerSession() {
        AtomicInteger callCount = new AtomicInteger(0);
        EmailService countingEmailService = new EmailService("smtp.example.com", 587, "sender@example.com", "dummy-secret", "sender@example.com", true, true, false) {
            @Override
            protected void sendRealEmailMultipart(String toEmail, String subject, String htmlContent, String plainTextContent) {
                callCount.incrementAndGet();
            }
        };

        LoginNotificationService notifService = new LoginNotificationService(countingEmailService, userRepository, accountRepository);
        SessionManager.Session session = SessionManager.createSession(testUser, testAccount);

        ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
        notifService.notifySuccessfulLogin(session, now);
        notifService.notifySuccessfulLogin(session, now);

        assertEquals(1, callCount.get(), "Duplicate calls for the same login session must only send one email");
    }

    @Test
    @DisplayName("5. SMTP delivery failure does NOT break login authentication and returns honest non-sensitive status")
    void testEmailFailureDoesNotBreakAuthentication() throws Exception {
        EmailService failingEmailService = new EmailService("smtp.example.com", 587, "sender@example.com", "super-secret-smtp-password", "sender@example.com", true, true, false) {
            @Override
            protected void sendRealEmailMultipart(String toEmail, String subject, String htmlContent, String plainTextContent) throws Exception {
                throw new jakarta.mail.AuthenticationFailedException("535-5.7.8 Username and Password not accepted (super-secret-smtp-password)");
            }
        };

        LoginNotificationService notifService = new LoginNotificationService(failingEmailService, userRepository, accountRepository);
        AuthHandler handler = new AuthHandler(authenticationService, registrationService, passwordResetService, otpService, accountRepository, notifService);

        String payload = "{\"email\":\"" + testUser.getEmail() + "\",\"password\":\"" + TEST_PASS + "\"}";
        MockExchange ex = new MockExchange("POST", "/api/auth/login", payload);
        handler.handle(ex);

        assertEquals(200, ex.responseCode, "Login must still succeed even if SMTP delivery fails");
        Map<String, Object> resp = JsonUtil.parseJsonObject(ex.getBody());
        assertEquals(true, resp.get("success"));

        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) resp.get("data");
        assertNotNull(data.get("sessionId"), "Valid session must still be issued");
        assertEquals(false, data.get("emailNotificationSent"));
        assertEquals("FAILED", data.get("emailNotificationStatus"));
        assertEquals("Login successful, but email notification could not be sent.", data.get("emailNotificationMessage"));

        // Never leak SMTP secrets or server exceptions in response
        assertFalse(ex.getBody().contains("super-secret-smtp-password"));
        assertFalse(ex.getBody().contains("535-5.7.8"));
    }

    static class MockExchange extends HttpExchange {
        private final String method;
        private final URI uri;
        private final byte[] bodyBytes;
        final Headers requestHeaders = new Headers();
        final Headers responseHeaders = new Headers();
        final ByteArrayOutputStream responseStream = new ByteArrayOutputStream();
        int responseCode = -1;

        MockExchange(String method, String path, String body) {
            this.method = method;
            this.uri = URI.create(path);
            this.bodyBytes = (body != null) ? body.getBytes(StandardCharsets.UTF_8) : new byte[0];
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
