package com.atm.controller;

import com.atm.exception.AtmException;
import com.atm.exception.InvalidPinException;
import com.atm.exception.UnauthorizedException;
import com.atm.service.OtpService;
import com.atm.service.UserProfileService;
import com.atm.util.JsonUtil;
import com.atm.util.SessionManager;
import com.atm.util.UserAgentUtil;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.URI;
import java.sql.SQLException;
import java.util.Map;

/**
 * Enterprise User Profile and Security Controller.
 * Endpoints:
 *   GET  /api/user/profile
 *   PUT  /api/user/profile
 *   POST /api/user/change-password
 *   POST /api/user/change-pin
 *   GET  /api/user/security
 *   POST /api/user/logout-all
 *   POST /api/user/request-email-change
 *   POST /api/user/verify-email-change
 */
public class UserProfileHandler extends BaseHandler {

    private final UserProfileService profileService;

    public UserProfileHandler() {
        this.profileService = new UserProfileService();
    }

    public UserProfileHandler(UserProfileService profileService) {
        this.profileService = profileService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        URI uri = exchange.getRequestURI();
        String path = uri.getPath();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            handleOptions(exchange);
            return;
        }

        try {
            // Strictly enforce session authentication for all profile & security operations
            SessionManager.Session session = requireAuthentication(exchange);
            Long userId = session.getUserId();
            Long accountId = session.getAccountId();

            if ("GET".equalsIgnoreCase(method)) {
                if (path.endsWith("/profile") || path.endsWith("/profile/")) {
                    handleGetProfile(exchange, userId, accountId);
                } else if (path.endsWith("/security") || path.endsWith("/security/")) {
                    handleGetSecurity(exchange, userId, accountId, session);
                } else if (path.endsWith("/sms-notifications") || path.endsWith("/sms-notifications/")) {
                    handleGetSmsNotifications(exchange, userId);
                } else {
                    sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Endpoint not found", 404));
                }
            } else if ("PUT".equalsIgnoreCase(method)) {
                if (path.endsWith("/profile") || path.endsWith("/profile/")) {
                    handleUpdateProfile(exchange, userId, accountId, session);
                } else if (path.endsWith("/sms-preferences") || path.endsWith("/sms-preferences/")) {
                    handleUpdateSmsPreferences(exchange, userId);
                } else {
                    sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Endpoint not found", 404));
                }
            } else if ("POST".equalsIgnoreCase(method)) {
                if (path.endsWith("/change-password")) {
                    handleChangePassword(exchange, userId, accountId, session);
                } else if (path.endsWith("/change-pin")) {
                    handleChangePin(exchange, session, userId, accountId);
                } else if (path.endsWith("/logout-all")) {
                    handleLogoutAll(exchange, userId, accountId);
                } else if (path.endsWith("/request-email-change")) {
                    handleRequestEmailChange(exchange, userId, accountId);
                } else if (path.endsWith("/verify-email-change")) {
                    handleVerifyEmailChange(exchange, userId, accountId);
                } else if (path.endsWith("/request-phone-update")) {
                    handleRequestPhoneUpdate(exchange, userId);
                } else if (path.endsWith("/verify-phone-update")) {
                    handleVerifyPhoneUpdate(exchange, userId);
                } else {
                    sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Endpoint not found", 404));
                }
            } else {
                sendJsonResponse(exchange, 405, JsonUtil.createErrorResponse("Method Not Allowed", 405));
            }

        } catch (UnauthorizedException e) {
            String expireCookie = SessionManager.buildCookieHeader("", true);
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401), expireCookie);
        } catch (InvalidPinException e) {
            java.util.Map<String, Object> err = JsonUtil.createErrorResponse(e.getMessage(), 401);
            err.put("pinError", true);
            err.put("failedAttempts", e.getFailedAttempts());
            err.put("remainingAttempts", e.getRemainingAttempts());
            err.put("maxAttempts", e.getMaxAttempts());
            err.put("loggedOut", e.isLoggedOut());
            String cookieHeader = e.isLoggedOut() ? SessionManager.buildCookieHeader("", true) : null;
            sendJsonResponse(exchange, 401, err, cookieHeader);
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (Exception e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Internal error: " + e.getMessage(), 500));
        }
    }

    // =========================================================================
    // 1. GET & UPDATE PROFILE
    // =========================================================================

    private void handleGetProfile(HttpExchange exchange, Long userId, Long accountId) throws IOException, SQLException, AtmException {
        Map<String, Object> profile = profileService.getProfile(userId, accountId);
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Profile retrieved successfully", profile));
    }

    private void handleUpdateProfile(HttpExchange exchange, Long userId, Long accountId, SessionManager.Session session)
            throws IOException, SQLException, AtmException {

        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);

        String fullName = (String) req.get("fullName");
        String phone = (String) req.get("phone");
        String address = (String) req.get("address");

        Map<String, Object> updated = profileService.updateProfile(userId, accountId, fullName, phone, address, session);
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Personal profile updated successfully.", updated));
    }

    // =========================================================================
    // 2. CHANGE PASSWORD
    // =========================================================================

    private void handleChangePassword(HttpExchange exchange, Long userId, Long accountId, SessionManager.Session session)
            throws IOException, SQLException, AtmException {

        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);

        String currentPassword = (String) req.get("currentPassword");
        String newPassword = (String) req.get("newPassword");
        String confirmPassword = (String) req.get("confirmPassword");

        profileService.changePassword(userId, accountId, currentPassword, newPassword, confirmPassword, session.getSessionId());
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                "Password changed successfully! Other active sessions have been safely invalidated.", null));
    }

    // =========================================================================
    // 3. CHANGE ATM PIN
    // =========================================================================

    private void handleChangePin(HttpExchange exchange, SessionManager.Session session, Long userId, Long accountId)
            throws IOException, SQLException, AtmException {

        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);

        String currentPin = (String) req.get("currentPin");
        String newPin = (String) req.get("newPin");
        String confirmPin = (String) req.get("confirmPin");

        String deviceInfo = UserAgentUtil.parseClientLabel(exchange.getRequestHeaders().getFirst("User-Agent"));
        profileService.changePin(session, accountId, userId, currentPin, newPin, confirmPin, deviceInfo);
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                "ATM Security PIN updated successfully. Use your new PIN for future terminal operations.", null));
    }

    // =========================================================================
    // 4. SECURITY AUDIT
    // =========================================================================

    private void handleGetSecurity(HttpExchange exchange, Long userId, Long accountId, SessionManager.Session session)
            throws IOException, SQLException, AtmException {

        Map<String, Object> sec = profileService.getSecurityInfo(userId, accountId, session);
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Security audit info retrieved", sec));
    }

    // =========================================================================
    // 5. EMAIL CHANGE
    // =========================================================================

    private void handleRequestEmailChange(HttpExchange exchange, Long userId, Long accountId) throws IOException {
        try {
            String body = readRequestBody(exchange);
            Map<String, Object> req = JsonUtil.parseJsonObject(body);

            String newEmail = (String) req.get("newEmail");
            profileService.requestEmailChange(userId, accountId, newEmail);

            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                    "A 6-digit confirmation code has been dispatched to " + newEmail + ". Please verify to complete the change.", null));
        } catch (OtpService.RateLimitException e) {
            sendJsonResponse(exchange, 429, JsonUtil.createErrorResponse(e.getMessage(), 429));
        } catch (AtmException e) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse(e.getMessage(), 400));
        } catch (Exception e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Failed to request email change: " + e.getMessage(), 500));
        }
    }

    private void handleVerifyEmailChange(HttpExchange exchange, Long userId, Long accountId) throws IOException {
        try {
            String body = readRequestBody(exchange);
            Map<String, Object> req = JsonUtil.parseJsonObject(body);

            String newEmail = (String) req.get("newEmail");
            String otp = (String) req.get("otp");

            profileService.verifyEmailChange(userId, accountId, newEmail, otp);
            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                    "Your email address has been updated and verified successfully.", null));
        } catch (OtpService.OtpExpiredException e) {
            sendJsonResponse(exchange, 410, JsonUtil.createErrorResponse(e.getMessage(), 410));
        } catch (OtpService.MaxAttemptsExceededException e) {
            sendJsonResponse(exchange, 429, JsonUtil.createErrorResponse(e.getMessage(), 429));
        } catch (AtmException e) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse(e.getMessage(), 400));
        } catch (Exception e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Failed to verify email update: " + e.getMessage(), 500));
        }
    }

    // =========================================================================
    // 6. LOGOUT FROM ALL DEVICES
    // =========================================================================

    private void handleLogoutAll(HttpExchange exchange, Long userId, Long accountId) throws IOException {
        profileService.logoutAll(userId, accountId);
        String cookieHeader = SessionManager.buildCookieHeader("", true);
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                "Successfully logged out from all active devices and sessions.", null), cookieHeader);
    }

    // =========================================================================
    // 7. SMS NOTIFICATIONS & MOBILE VERIFICATION
    // =========================================================================

    private void handleUpdateSmsPreferences(HttpExchange exchange, Long userId) throws IOException, SQLException, AtmException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);

        boolean alertsEnabled = req.containsKey("smsAlertsEnabled") ? Boolean.parseBoolean(String.valueOf(req.get("smsAlertsEnabled"))) : true;
        boolean deposit = req.containsKey("smsDepositAlerts") ? Boolean.parseBoolean(String.valueOf(req.get("smsDepositAlerts"))) : true;
        boolean withdrawal = req.containsKey("smsWithdrawalAlerts") ? Boolean.parseBoolean(String.valueOf(req.get("smsWithdrawalAlerts"))) : true;
        boolean transfer = req.containsKey("smsTransferAlerts") ? Boolean.parseBoolean(String.valueOf(req.get("smsTransferAlerts"))) : true;
        boolean transferOtp = req.containsKey("smsTransferOtpRequired") ? Boolean.parseBoolean(String.valueOf(req.get("smsTransferOtpRequired"))) : false;

        profileService.updateSmsPreferences(userId, alertsEnabled, deposit, withdrawal, transfer, transferOtp);
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("SMS alert preferences updated successfully.", null));
    }

    private void handleRequestPhoneUpdate(HttpExchange exchange, Long userId) throws IOException {
        try {
            String body = readRequestBody(exchange);
            Map<String, Object> req = JsonUtil.parseJsonObject(body);
            String phone = (String) req.get("phone");

            Map<String, Object> result = profileService.requestPhoneUpdate(userId, phone);
            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Verification code dispatched successfully.", result));
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (Exception e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Failed to dispatch phone verification OTP: " + e.getMessage(), 500));
        }
    }

    private void handleVerifyPhoneUpdate(HttpExchange exchange, Long userId) throws IOException {
        try {
            String body = readRequestBody(exchange);
            Map<String, Object> req = JsonUtil.parseJsonObject(body);
            String phone = (String) req.get("phone");
            String otp = (String) req.get("otp");

            Map<String, Object> result = profileService.verifyPhoneUpdate(userId, phone, otp);
            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Phone verified and updated successfully.", result));
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (Exception e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Failed to verify mobile OTP: " + e.getMessage(), 500));
        }
    }

    private void handleGetSmsNotifications(HttpExchange exchange, Long userId) throws IOException, SQLException {
        java.util.List<com.atm.model.SmsNotification> notifications = profileService.getSmsNotifications(userId, 30);
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("SMS notification history retrieved successfully.", notifications));
    }
}
