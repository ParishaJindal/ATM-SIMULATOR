package com.atm;

import com.atm.controller.UserProfileHandler;
import com.atm.database.DatabaseConnection;
import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.UserRepository;
import com.atm.service.UserProfileService;
import com.atm.util.JsonUtil;
import com.atm.util.PasswordHasher;
import com.atm.util.SessionManager;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class UserProfileApiIntegrationTest {

    private static UserProfileHandler handler;
    private static User testUser;
    private static BankAccount testAccount;
    private static SessionManager.Session testSession;
    private static final String DEFAULT_PASS = "VaultX#Pass2026";
    private static final String DEFAULT_PIN = "9482";

    @BeforeAll
    static void init() throws Exception {
        DatabaseConnection.initializeDatabase();
        handler = new UserProfileHandler();

        UserRepository userRepo = new UserRepository();
        AccountRepository accRepo = new AccountRepository();

        String email = "api_user_" + System.currentTimeMillis() + "@vaultx.bank";
        User user = new User();
        user.setFullName("Grace Hopper");
        user.setEmail(email);
        user.setPasswordHash(PasswordHasher.hashPassword(DEFAULT_PASS));
        user.setEmailVerified(true);
        testUser = userRepo.save(user);

        BankAccount account = new BankAccount();
        account.setUserId(testUser.getUserId());
        account.setAccountNumber(accRepo.generateUniqueAccountNumber());
        account.setHolderName(testUser.getFullName());
        account.setPinHash(PasswordHasher.hashPin(DEFAULT_PIN));
        account.setBalance(new java.math.BigDecimal("7500.00"));
        testAccount = accRepo.save(account);

        testSession = SessionManager.createSession(testUser, testAccount);
    }

    @Test
    @DisplayName("API Test: GET /api/user/profile requires valid session authentication (401)")
    void testGetProfileUnauthenticated() throws Exception {
        MockHttpExchange exchange = new MockHttpExchange("GET", "/api/user/profile", null, null);
        handler.handle(exchange);

        assertEquals(401, exchange.responseCode);
        Map<String, Object> resp = JsonUtil.parseJsonObject(exchange.getResponseBodyAsString());
        assertEquals(false, resp.get("success"));
    }

    @Test
    @DisplayName("API Test: GET /api/user/profile returns 200 with authentic user data")
    void testGetProfileAuthenticated() throws Exception {
        String cookie = SessionManager.COOKIE_NAME + "=" + testSession.getSessionId();
        MockHttpExchange exchange = new MockHttpExchange("GET", "/api/user/profile", null, cookie);
        handler.handle(exchange);

        assertEquals(200, exchange.responseCode);
        String body = exchange.getResponseBodyAsString();
        assertTrue(body.contains("Grace Hopper"));
        assertTrue(body.contains(testUser.getEmail()));
    }

    @Test
    @DisplayName("API Test: PUT /api/user/profile updates personal details and persists (200)")
    void testUpdateProfileApi() throws Exception {
        String cookie = SessionManager.COOKIE_NAME + "=" + testSession.getSessionId();
        String jsonPayload = "{\"fullName\":\"Grace Brewster Hopper\",\"phone\":\"+1-555-4433\",\"address\":\"Arlington, Virginia\"}";

        MockHttpExchange exchange = new MockHttpExchange("PUT", "/api/user/profile", jsonPayload, cookie);
        handler.handle(exchange);

        assertEquals(200, exchange.responseCode);
        String body = exchange.getResponseBodyAsString();
        assertTrue(body.contains("Grace Brewster Hopper"));
        assertTrue(body.contains("Arlington, Virginia"));
    }

    @Test
    @DisplayName("API Test: POST /api/user/change-password rejects incorrect current password (400)")
    void testChangePasswordWrongCurrent() throws Exception {
        String cookie = SessionManager.COOKIE_NAME + "=" + testSession.getSessionId();
        String jsonPayload = "{\"currentPassword\":\"WrongPwd!1\",\"newPassword\":\"NewValid@2026\",\"confirmPassword\":\"NewValid@2026\"}";

        MockHttpExchange exchange = new MockHttpExchange("POST", "/api/user/change-password", jsonPayload, cookie);
        handler.handle(exchange);

        assertEquals(400, exchange.responseCode);
        String body = exchange.getResponseBodyAsString();
        assertTrue(body.contains("incorrect"));
    }

    @Test
    @DisplayName("API Test: POST /api/user/change-pin rejects weak/sequential PIN (400)")
    void testChangePinRejectsSequential() throws Exception {
        String cookie = SessionManager.COOKIE_NAME + "=" + testSession.getSessionId();
        String jsonPayload = "{\"currentPin\":\"" + DEFAULT_PIN + "\",\"newPin\":\"1234\",\"confirmPin\":\"1234\"}";

        MockHttpExchange exchange = new MockHttpExchange("POST", "/api/user/change-pin", jsonPayload, cookie);
        handler.handle(exchange);

        assertEquals(400, exchange.responseCode);
        String body = exchange.getResponseBodyAsString();
        assertTrue(body.contains("too simple"));
    }

    @Test
    @DisplayName("API Test: POST /api/user/change-pin updates PIN successfully (200)")
    void testChangePinSuccess() throws Exception {
        String cookie = SessionManager.COOKIE_NAME + "=" + testSession.getSessionId();
        String jsonPayload = "{\"currentPin\":\"" + DEFAULT_PIN + "\",\"newPin\":\"7462\",\"confirmPin\":\"7462\"}";

        MockHttpExchange exchange = new MockHttpExchange("POST", "/api/user/change-pin", jsonPayload, cookie);
        handler.handle(exchange);

        assertEquals(200, exchange.responseCode);
        String body = exchange.getResponseBodyAsString();
        assertTrue(body.contains("updated successfully"));
    }

    @Test
    @DisplayName("API Test: GET /api/user/security returns active sessions and verification (200)")
    void testGetSecurity() throws Exception {
        String cookie = SessionManager.COOKIE_NAME + "=" + testSession.getSessionId();
        MockHttpExchange exchange = new MockHttpExchange("GET", "/api/user/security", null, cookie);
        handler.handle(exchange);

        assertEquals(200, exchange.responseCode);
        String body = exchange.getResponseBodyAsString();
        assertTrue(body.contains("emailVerified"));
        assertTrue(body.contains("activeSessionsCount"));
    }

    /**
     * Standalone MockHttpExchange implementing com.sun.net.httpserver.HttpExchange
     * for direct, in-memory testing of REST controllers without opening network ports.
     */
    static class MockHttpExchange extends com.sun.net.httpserver.HttpExchange {
        private final String method;
        private final URI uri;
        private final byte[] requestBodyBytes;
        private final com.sun.net.httpserver.Headers requestHeaders = new com.sun.net.httpserver.Headers();
        private final com.sun.net.httpserver.Headers responseHeaders = new com.sun.net.httpserver.Headers();
        private final ByteArrayOutputStream responseStream = new ByteArrayOutputStream();
        int responseCode = -1;

        MockHttpExchange(String method, String path, String body, String cookie) {
            this.method = method;
            this.uri = URI.create(path);
            this.requestBodyBytes = (body != null) ? body.getBytes(StandardCharsets.UTF_8) : new byte[0];
            if (cookie != null) {
                requestHeaders.set("Cookie", cookie);
            }
        }

        @Override public com.sun.net.httpserver.Headers getRequestHeaders() { return requestHeaders; }
        @Override public com.sun.net.httpserver.Headers getResponseHeaders() { return responseHeaders; }
        @Override public URI getRequestURI() { return uri; }
        @Override public String getRequestMethod() { return method; }
        @Override public com.sun.net.httpserver.HttpContext getHttpContext() { return null; }
        @Override public void close() {}
        @Override public InputStream getRequestBody() { return new ByteArrayInputStream(requestBodyBytes); }
        @Override public OutputStream getResponseBody() { return responseStream; }
        @Override public void sendResponseHeaders(int rCode, long responseLength) { this.responseCode = rCode; }
        @Override public InetSocketAddress getRemoteAddress() { return new InetSocketAddress("127.0.0.1", 12345); }
        @Override public int getResponseCode() { return responseCode; }
        @Override public InetSocketAddress getLocalAddress() { return new InetSocketAddress("127.0.0.1", 8080); }
        @Override public String getProtocol() { return "HTTP/1.1"; }
        @Override public Object getAttribute(String name) { return null; }
        @Override public void setAttribute(String name, Object value) {}
        @Override public void setStreams(InputStream i, OutputStream o) {}
        @Override public com.sun.net.httpserver.HttpPrincipal getPrincipal() { return null; }

        String getResponseBodyAsString() {
            return responseStream.toString(StandardCharsets.UTF_8);
        }
    }
}

