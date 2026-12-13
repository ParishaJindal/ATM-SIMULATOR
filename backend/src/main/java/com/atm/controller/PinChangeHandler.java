package com.atm.controller;

import com.atm.exception.AtmException;
import com.atm.exception.InvalidPinException;
import com.atm.exception.UnauthorizedException;
import com.atm.service.PinChangeService;
import com.atm.util.JsonUtil;
import com.atm.util.SessionManager;
import com.atm.util.UserAgentUtil;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

/**
 * REST API Handler for ATM PIN modification operations.
 * Route: POST /api/user/change-pin or /api/account/change-pin
 */
public class PinChangeHandler extends BaseHandler {

    private final PinChangeService pinChangeService;

    public PinChangeHandler() {
        this.pinChangeService = new PinChangeService();
    }

    public PinChangeHandler(PinChangeService pinChangeService) {
        this.pinChangeService = pinChangeService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            handleOptions(exchange);
            return;
        }

        if (!"POST".equalsIgnoreCase(method)) {
            sendJsonResponse(exchange, 405, JsonUtil.createErrorResponse("Method Not Allowed. Use POST.", 405));
            return;
        }

        try {
            SessionManager.Session session = requireAuthentication(exchange);
            Long accountId = session.getAccountId();
            Long userId = session.getUserId();

            String body = readRequestBody(exchange);
            Map<String, Object> req = JsonUtil.parseJsonObject(body);

            String currentPin = (String) req.get("currentPin");
            String newPin = (String) req.get("newPin");
            String confirmPin = (String) req.get("confirmPin");

            String deviceInfo = UserAgentUtil.parseClientLabel(exchange.getRequestHeaders().getFirst("User-Agent"));
            pinChangeService.changePin(session, accountId, userId, currentPin, newPin, confirmPin, deviceInfo);

            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                    "Your ATM PIN has been updated successfully.", null));

        } catch (UnauthorizedException e) {
            String expireCookie = SessionManager.buildCookieHeader("", true);
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401), expireCookie);
        } catch (InvalidPinException e) {
            Map<String, Object> err = JsonUtil.createErrorResponse(e.getMessage(), 401);
            err.put("pinError", true);
            err.put("failedAttempts", e.getFailedAttempts());
            err.put("remainingAttempts", e.getRemainingAttempts());
            err.put("maxAttempts", e.getMaxAttempts());
            err.put("loggedOut", e.isLoggedOut());
            String cookieHeader = e.isLoggedOut() ? SessionManager.buildCookieHeader("", true) : null;
            sendJsonResponse(exchange, 401, err, cookieHeader);
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database error processing PIN change: " + e.getMessage(), 500));
        } catch (Exception e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Internal server error: " + e.getMessage(), 500));
        }
    }
}

