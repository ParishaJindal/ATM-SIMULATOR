package com.atm.controller;

import com.atm.exception.AtmException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.LoginActivity;
import com.atm.model.SecurityEvent;
import com.atm.model.SecurityOverview;
import com.atm.model.UserSession;
import com.atm.service.SecurityCenterService;
import com.atm.util.JsonUtil;
import com.atm.util.SessionManager;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.URI;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * REST API Controller for the VaultX Account Security Center.
 * Exposes endpoints for security overview metrics, login audit records,
 * active session management, security activity logs, and remote session revocation.
 */
public class SecurityCenterHandler extends BaseHandler {

    private static final Logger LOGGER = Logger.getLogger(SecurityCenterHandler.class.getName());

    private final SecurityCenterService securityCenterService;

    public SecurityCenterHandler() {
        this.securityCenterService = new SecurityCenterService();
    }

    public SecurityCenterHandler(SecurityCenterService securityCenterService) {
        this.securityCenterService = securityCenterService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        URI uri = exchange.getRequestURI();
        String path = uri.getPath();

        if ("OPTIONS".equals(method)) {
            handleOptions(exchange);
            return;
        }

        try {
            // All Security Center operations strictly require an active authenticated user session
            SessionManager.Session session = requireAuthentication(exchange);
            Long userId = session.getUserId();
            Long accountId = session.getAccountId();

            if (userId == null) {
                sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse("User identification not found in session.", 401));
                return;
            }

            if ("GET".equals(method)) {
                Map<String, String> params = parseQueryParams(uri.getQuery());

                if (path.endsWith("/overview")) {
                    handleGetOverview(exchange, session, userId, accountId);
                } else if (path.endsWith("/login-activity")) {
                    int limit = parseInteger(params.get("limit"), 20, 1, 100);
                    int offset = parseInteger(params.get("offset"), 0, 0, 10000);
                    handleGetLoginActivity(exchange, userId, limit, offset);
                } else if (path.endsWith("/failed-attempts")) {
                    handleGetFailedAttempts(exchange, session, userId, accountId);
                } else if (path.endsWith("/pin-attempts")) {
                    handleGetPinAttempts(exchange, session);
                } else if (path.endsWith("/sessions")) {
                    handleGetActiveSessions(exchange, userId, session.getSessionId());
                } else if (path.endsWith("/events")) {
                    int limit = parseInteger(params.get("limit"), 20, 1, 100);
                    handleGetSecurityEvents(exchange, userId, limit);
                } else {
                    sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Security endpoint not found: " + path, 404));
                }

            } else if ("POST".equals(method)) {
                if (path.endsWith("/revoke-session")) {
                    handleRevokeSession(exchange, session);
                } else if (path.endsWith("/logout-others")) {
                    handleLogoutOthers(exchange, session);
                } else if (path.endsWith("/logout-all")) {
                    handleLogoutAll(exchange, session);
                } else {
                    sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Security action endpoint not found: " + path, 404));
                }

            } else {
                sendJsonResponse(exchange, 405, JsonUtil.createErrorResponse("Method Not Allowed: " + method, 405));
            }

        } catch (UnauthorizedException e) {
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401));
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode() > 0 ? e.getStatusCode() : 400,
                    JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode() > 0 ? e.getStatusCode() : 400));
        } catch (SQLException e) {
            LOGGER.severe("Database error in SecurityCenterHandler: " + e.getMessage());
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database error processing security request: " + e.getMessage(), 500));
        } catch (Exception e) {
            LOGGER.severe("Unexpected error in SecurityCenterHandler: " + e.getMessage());
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Internal server error: " + e.getMessage(), 500));
        }
    }

    private void handleGetOverview(HttpExchange exchange, SessionManager.Session session, Long userId, Long accountId) throws SQLException, IOException {
        SecurityOverview overview = securityCenterService.getSecurityOverview(userId, accountId);
        overview.setRecentFailedAttempts(Math.max(overview.getRecentFailedAttempts(), session.getPinFailedAttempts()));
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Security overview retrieved successfully.", overview));
    }

    private void handleGetPinAttempts(HttpExchange exchange, SessionManager.Session session) throws IOException {
        int failed = session.getPinFailedAttempts();
        int max = com.atm.service.AtmPinSecurityService.MAX_PIN_ATTEMPTS;
        int remaining = Math.max(0, max - failed);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("failedAttempts", failed);
        data.put("remainingAttempts", remaining);
        data.put("maxAttempts", max);
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("ATM PIN attempt status retrieved.", data));
    }

    private void handleGetLoginActivity(HttpExchange exchange, Long userId, int limit, int offset) throws SQLException, IOException {
        List<LoginActivity> activities = securityCenterService.getRecentLoginActivity(userId, limit, offset);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("activities", activities);
        data.put("count", activities.size());
        data.put("limit", limit);
        data.put("offset", offset);
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Login activity retrieved successfully.", data));
    }

    private void handleGetFailedAttempts(HttpExchange exchange, SessionManager.Session session, Long userId, Long accountId) throws SQLException, IOException {
        SecurityOverview overview = securityCenterService.getSecurityOverview(userId, accountId);
        int currentFailed = Math.max(overview.getRecentFailedAttempts(), session.getPinFailedAttempts());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("failedLoginAttempts30Days", overview.getFailedLoginAttempts30Days());
        data.put("recentFailedAttempts", currentFailed);
        data.put("remainingAttempts", Math.max(0, 3 - currentFailed));
        data.put("lastFailedAttemptTime", overview.getLastFailedAttemptTime());
        data.put("isLocked", overview.isLocked());
        data.put("lockoutRemainingSeconds", overview.getLockoutRemainingSeconds());
        data.put("explanation", "Three consecutive incorrect ATM PIN attempts automatically log you out and invalidate your session.");
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Failed login attempts data retrieved.", data));
    }

    private void handleGetActiveSessions(HttpExchange exchange, Long userId, String currentSessionToken) throws SQLException, IOException {
        List<UserSession> sessions = securityCenterService.getActiveSessions(userId, currentSessionToken);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessions", sessions);
        data.put("activeCount", sessions.size());
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Active sessions retrieved successfully.", data));
    }

    private void handleGetSecurityEvents(HttpExchange exchange, Long userId, int limit) throws SQLException, IOException {
        List<SecurityEvent> events = securityCenterService.getSecurityEvents(userId, limit);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("events", events);
        data.put("count", events.size());
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Security events retrieved successfully.", data));
    }

    private void handleRevokeSession(HttpExchange exchange, SessionManager.Session session) throws IOException, SQLException, AtmException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);
        String publicId = (String) req.get("publicId");

        if (publicId == null || publicId.trim().isEmpty()) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("publicId is required to revoke a session.", 400));
            return;
        }

        boolean isCurrent = publicId.trim().equals(session.getPublicId());
        boolean success = securityCenterService.revokeSession(session.getUserId(), publicId.trim(), session.getSessionId());

        if (success) {
            String cookieHeader = null;
            if (isCurrent) {
                // If revoking the current session, clear the auth cookie
                cookieHeader = SessionManager.buildCookieHeader("", true);
            }
            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                    "Session successfully revoked.", Map.of("revokedPublicId", publicId, "revokedCurrent", isCurrent)), cookieHeader);
        } else {
            sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Session not found or already revoked.", 404));
        }
    }

    private void handleLogoutOthers(HttpExchange exchange, SessionManager.Session session) throws IOException, SQLException, AtmException {
        securityCenterService.logoutOtherSessions(session.getUserId(), session.getSessionId());
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                "Logged out from all other active sessions successfully.", Map.of("currentPublicId", session.getPublicId())));
    }

    private void handleLogoutAll(HttpExchange exchange, SessionManager.Session session) throws IOException, SQLException {
        securityCenterService.logoutAllSessions(session.getUserId());
        String expireCookie = SessionManager.buildCookieHeader("", true);
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                "Logged out from all devices and sessions.", null), expireCookie);
    }

    private Map<String, String> parseQueryParams(String query) {
        Map<String, String> map = new HashMap<>();
        if (query == null || query.trim().isEmpty()) {
            return map;
        }
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                try {
                    map.put(kv[0], java.net.URLDecoder.decode(kv[1], java.nio.charset.StandardCharsets.UTF_8));
                } catch (Exception ignored) {
                    map.put(kv[0], kv[1]);
                }
            } else if (kv.length == 1) {
                map.put(kv[0], "");
            }
        }
        return map;
    }

    private int parseInteger(String val, int defaultValue, int min, int max) {
        if (val == null || val.trim().isEmpty()) return defaultValue;
        try {
            int parsed = Integer.parseInt(val.trim());
            return Math.max(min, Math.min(max, parsed));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}

