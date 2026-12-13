package com.atm.controller;

import com.atm.exception.AccountLockedException;
import com.atm.exception.AccountNotFoundException;
import com.atm.exception.AtmException;
import com.atm.exception.InvalidPinException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.service.AuthenticationService;
import com.atm.service.EmailService;
import com.atm.service.LoginNotificationService;
import com.atm.service.OtpService;
import com.atm.service.PasswordResetService;
import com.atm.service.RegistrationService;
import com.atm.util.JsonUtil;
import com.atm.util.PasswordHasher;
import com.atm.util.SessionManager;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Enterprise Authentication Controller.
 * Handles Signup, Email OTP Verification, Login, Logout, Password Recovery, and Session Introspection.
 */
public class AuthHandler extends BaseHandler {

    private final AuthenticationService authService;
    private final RegistrationService registrationService;
    private final PasswordResetService passwordResetService;
    private final OtpService otpService;
    private final AccountRepository accountRepository;
    private final com.atm.repository.UserRepository userRepository;
    private final com.atm.repository.LoginActivityRepository loginActivityRepository;
    private final com.atm.repository.SecurityEventRepository securityEventRepository;
    private final com.atm.repository.UserSessionRepository userSessionRepository;
    private final LoginNotificationService loginNotificationService;

    public AuthHandler() {
        this.authService = new AuthenticationService();
        this.registrationService = new RegistrationService();
        this.passwordResetService = new PasswordResetService();
        this.otpService = new OtpService();
        this.accountRepository = new AccountRepository();
        this.userRepository = new com.atm.repository.UserRepository();
        this.loginActivityRepository = new com.atm.repository.LoginActivityRepository();
        this.securityEventRepository = new com.atm.repository.SecurityEventRepository();
        this.userSessionRepository = new com.atm.repository.UserSessionRepository();
        this.loginNotificationService = new LoginNotificationService(new EmailService(), this.userRepository, this.accountRepository);
    }

    public AuthHandler(AuthenticationService authService,
                       RegistrationService registrationService,
                       PasswordResetService passwordResetService,
                       OtpService otpService,
                       AccountRepository accountRepository) {
        this(authService, registrationService, passwordResetService, otpService, accountRepository, new LoginNotificationService());
    }

    public AuthHandler(AuthenticationService authService,
                       RegistrationService registrationService,
                       PasswordResetService passwordResetService,
                       OtpService otpService,
                       AccountRepository accountRepository,
                       LoginNotificationService loginNotificationService) {
        this.authService = authService;
        this.registrationService = registrationService;
        this.passwordResetService = passwordResetService;
        this.otpService = otpService;
        this.accountRepository = accountRepository;
        this.userRepository = new com.atm.repository.UserRepository();
        this.loginActivityRepository = new com.atm.repository.LoginActivityRepository();
        this.securityEventRepository = new com.atm.repository.SecurityEventRepository();
        this.userSessionRepository = new com.atm.repository.UserSessionRepository();
        this.loginNotificationService = loginNotificationService != null ? loginNotificationService : new LoginNotificationService();
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            handleOptions(exchange);
            return;
        }

        try {
            if ("POST".equalsIgnoreCase(method)) {
                if (path.endsWith("/signup")) {
                    handleSignup(exchange);
                } else if (path.endsWith("/verify-email")) {
                    handleVerifyEmail(exchange);
                } else if (path.endsWith("/resend-otp")) {
                    handleResendOtp(exchange);
                } else if (path.endsWith("/login")) {
                    handleLogin(exchange);
                } else if (path.endsWith("/logout")) {
                    handleLogout(exchange);
                } else if (path.endsWith("/forgot-password")) {
                    handleForgotPassword(exchange);
                } else if (path.endsWith("/verify-reset-otp")) {
                    handleVerifyResetOtp(exchange);
                } else if (path.endsWith("/reset-password")) {
                    handleResetPassword(exchange);
                } else if (path.endsWith("/set-pin")) {
                    handleSetPin(exchange);
                } else {
                    sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Endpoint not found", 404));
                }
            } else if ("GET".equalsIgnoreCase(method)) {
                if (path.endsWith("/session") || path.endsWith("/check")) {
                    handleSessionCheck(exchange);
                } else {
                    sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Endpoint not found", 404));
                }
            } else {
                sendJsonResponse(exchange, 405, JsonUtil.createErrorResponse("Method Not Allowed", 405));
            }
        } catch (Exception ex) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Internal Server Error: " + ex.getMessage(), 500));
        }
    }

    // =========================================================================
    // 1. REGISTRATION & SIGNUP
    // =========================================================================

    private void handleSignup(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);

        String fullName = (String) req.get("fullName");
        String email = (String) req.get("email");
        String phone = (String) req.get("phone");
        String password = (String) req.get("password");
        String confirmPassword = (String) req.get("confirmPassword");

        try {
            BankAccount account = registrationService.registerUser(fullName, email, phone, password, confirmPassword);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("email", email.trim().toLowerCase());
            data.put("fullName", fullName.trim());
            data.put("accountNumber", account.getAccountNumber());
            data.put("accountId", account.getAccountId());

            int len = account.getAccountNumber().length();
            String masked = (len >= 4) ? "•••• •••• " + account.getAccountNumber().substring(len - 4) : "****";
            data.put("maskedAccount", masked);

            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                    "Account registered successfully! Please sign in with your email and password.", data));
        } catch (AtmException e) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse(e.getMessage(), 400));
        } catch (Exception e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Failed to process registration: " + e.getMessage(), 500));
        }
    }

    private void handleVerifyEmail(HttpExchange exchange) throws IOException {
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                "Email verification is already complete. You can sign in directly.", null));
    }

    private void handleResendOtp(HttpExchange exchange) throws IOException {
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                "Email OTP verification is no longer required.", null));
    }

    // =========================================================================
    // 2. LOGIN & LOGOUT (Dual-mode: Web Email+Password & ATM Card/PIN)
    // =========================================================================

    private void handleLogin(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);

        String email = (String) req.get("email");
        String password = (String) req.get("password");
        String accountNumber = (String) req.get("accountNumber");
        String pin = (String) req.get("pin");

        String ua = exchange.getRequestHeaders().getFirst("User-Agent");
        String clientIp = com.atm.util.UserAgentUtil.extractClientIp(exchange);
        String browser = com.atm.util.UserAgentUtil.parseBrowser(ua);
        String device = com.atm.util.UserAgentUtil.parseDevice(ua);
        String clientLabel = com.atm.util.UserAgentUtil.parseClientLabel(ua);

        try {
            SessionManager.Session session;

            // Mode A: Modern Web Banking Login (Email + Password)
            if (email != null && !email.trim().isEmpty() && password != null) {
                session = authService.authenticateByEmail(email.trim(), password);
            }
            // Mode B: ATM Terminal Mode (12-Digit Account Number + 4-Digit PIN)
            else if (accountNumber != null && pin != null) {
                session = authService.authenticate(accountNumber.trim(), pin.trim());
            } else {
                sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse(
                        "Please provide either Email & Password or Account Number & PIN.", 400));
                return;
            }

            // Update session device metadata
            session.setDeviceInfo(clientLabel);
            session.setIpAddress(clientIp);
            try {
                userSessionRepository.updateDeviceInfoAndIp(
                        SessionManager.hashToken(session.getSessionId()), clientLabel, clientIp);
            } catch (Exception ignored) {}

            // Record successful login audit activity
            try {
                com.atm.model.LoginActivity act = new com.atm.model.LoginActivity(
                        null, session.getUserId(), session.getAccountId(),
                        "LOGIN_SUCCESS", java.time.LocalDateTime.now(), browser, device, clientIp, "SUCCESSFUL");
                loginActivityRepository.save(act);

                com.atm.model.SecurityEvent sec = new com.atm.model.SecurityEvent(
                        null, session.getUserId(), "LOGIN_SUCCESS",
                        "Signed in successfully via " + clientLabel, clientLabel, java.time.LocalDateTime.now());
                securityEventRepository.save(sec);
            } catch (Exception ignored) {}

            // Dispatch real login notification email strictly after successful authentication
            // Never fails login or exposes SMTP credentials
            EmailService.EmailDeliveryResult emailResult = loginNotificationService.notifySuccessfulLogin(session);

            // Issue secure session cookie
            String cookieHeader = SessionManager.buildCookieHeader(session.getSessionId(), false);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("accountId", session.getAccountId());
            data.put("accountNumber", session.getAccountNumber());
            data.put("holderName", session.getHolderName());
            int failedPin = session.getPinFailedAttempts();
            data.put("pinFailedAttempts", failedPin);
            data.put("pinRemainingAttempts", Math.max(0, com.atm.service.AtmPinSecurityService.MAX_PIN_ATTEMPTS - failedPin));
            data.put("pinMaxAttempts", com.atm.service.AtmPinSecurityService.MAX_PIN_ATTEMPTS);
            data.put("sessionId", session.getSessionId());
            data.put("emailNotificationSent", emailResult.isSent());
            data.put("emailNotificationStatus", emailResult.getStatus());
            data.put("emailNotificationMessage", emailResult.getUserMessage());

            String accNum = session.getAccountNumber();
            if (accNum != null && accNum.length() >= 4) {
                data.put("maskedAccount", "•••• •••• " + accNum.substring(accNum.length() - 4));
            } else {
                data.put("maskedAccount", "****");
            }

            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Authentication successful", data), cookieHeader);

        } catch (UnauthorizedException e) {
            recordFailedAttempt(email, accountNumber, browser, device, clientIp, clientLabel, "FAILED_CREDENTIALS");
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401));
        } catch (AccountNotFoundException e) {
            recordFailedAttempt(email, accountNumber, browser, device, clientIp, clientLabel, "ACCOUNT_NOT_FOUND");
            sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse(e.getMessage(), 404));
        } catch (InvalidPinException e) {
            recordFailedAttempt(email, accountNumber, browser, device, clientIp, clientLabel, "INVALID_PIN");
            Map<String, Object> err = JsonUtil.createErrorResponse(e.getMessage(), 401);
            err.put("remainingAttempts", e.getRemainingAttempts());
            sendJsonResponse(exchange, 401, err);
        } catch (AccountLockedException e) {
            recordFailedAttempt(email, accountNumber, browser, device, clientIp, clientLabel, "ACCOUNT_LOCKED");
            sendJsonResponse(exchange, 403, JsonUtil.createErrorResponse(e.getMessage(), 403));
        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database error during authentication: " + e.getMessage(), 500));
        }
    }

    private void recordFailedAttempt(String email, String accountNumber, String browser, String device, String ip, String clientLabel, String outcome) {
        try {
            Long userId = null;
            Long accountId = null;
            if (email != null && !email.trim().isEmpty()) {
                Optional<User> uOpt = userRepository.findByEmail(email.trim().toLowerCase());
                if (uOpt.isPresent()) {
                    userId = uOpt.get().getUserId();
                    Optional<BankAccount> aOpt = accountRepository.findByUserId(userId);
                    if (aOpt.isPresent()) accountId = aOpt.get().getAccountId();
                }
            } else if (accountNumber != null && !accountNumber.trim().isEmpty()) {
                Optional<BankAccount> aOpt = accountRepository.findByAccountNumber(accountNumber.trim());
                if (aOpt.isPresent()) {
                    accountId = aOpt.get().getAccountId();
                    userId = aOpt.get().getUserId();
                }
            }

            if (userId != null) {
                com.atm.model.LoginActivity act = new com.atm.model.LoginActivity(
                        null, userId, accountId, "LOGIN_FAILED", java.time.LocalDateTime.now(),
                        browser, device, ip, outcome);
                loginActivityRepository.save(act);

                String secEventType = "LOGIN_FAILED";
                String secDesc = "Failed login attempt (" + outcome + ") from " + clientLabel;
                if ("INVALID_PIN".equals(outcome)) {
                    secEventType = com.atm.service.AtmPinSecurityService.EVENT_PIN_FAILED;
                    secDesc = "Failed ATM Terminal PIN authentication for account ID " + accountId + " from " + clientLabel;
                } else if ("ACCOUNT_LOCKED".equals(outcome)) {
                    secEventType = com.atm.service.AtmPinSecurityService.EVENT_PIN_LOCKOUT;
                    secDesc = "Account ID " + accountId + " locked after 3 failed ATM PIN attempts from " + clientLabel;
                }
                com.atm.model.SecurityEvent sec = new com.atm.model.SecurityEvent(
                        null, userId, secEventType, secDesc, clientLabel, java.time.LocalDateTime.now());
                securityEventRepository.save(sec);
            }
        } catch (Exception ignored) {}
    }

    private void handleLogout(HttpExchange exchange) throws IOException {
        String cookieHeader = exchange.getRequestHeaders().getFirst("Cookie");
        String sessionId = SessionManager.extractSessionIdFromCookie(cookieHeader);

        if (sessionId != null) {
            Optional<SessionManager.Session> sessOpt = SessionManager.getSession(sessionId);
            if (sessOpt.isPresent()) {
                SessionManager.Session s = sessOpt.get();
                if (s.getUserId() != null) {
                    try {
                        String ua = exchange.getRequestHeaders().getFirst("User-Agent");
                        String clientLabel = com.atm.util.UserAgentUtil.parseClientLabel(ua);
                        securityEventRepository.save(new com.atm.model.SecurityEvent(
                                null, s.getUserId(), "LOGOUT", "User logged out from " + clientLabel, clientLabel, java.time.LocalDateTime.now()));
                    } catch (Exception ignored) {}
                }
            }
            authService.logout(sessionId);
        }

        // Expire cookie
        String expireCookie = SessionManager.buildCookieHeader("", true);
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Logged out successfully.", null), expireCookie);
    }

    // =========================================================================
    // 3. PASSWORD RECOVERY (Forgot Password & Reset)
    // =========================================================================

    private void handleForgotPassword(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);

        String email = (String) req.get("email");
        if (email == null || email.trim().isEmpty()) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("Email address is required.", 400));
            return;
        }

        passwordResetService.requestPasswordReset(email.trim());

        // Always return generic confirmation to prevent user enumeration
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                "If an account exists with this email address, a 6-digit recovery code has been sent.", null));
    }

    private void handleVerifyResetOtp(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);

        String email = (String) req.get("email");
        String otp = (String) req.get("otp");

        try {
            boolean valid = passwordResetService.verifyResetOtp(email, otp);
            if (valid) {
                sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                        "Code verified successfully. You may now choose a new password.", null));
            } else {
                sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("Invalid verification code.", 400));
            }
        } catch (OtpService.OtpExpiredException e) {
            sendJsonResponse(exchange, 410, JsonUtil.createErrorResponse(e.getMessage(), 410));
        } catch (OtpService.InvalidOtpException e) {
            Map<String, Object> err = JsonUtil.createErrorResponse(e.getMessage(), 401);
            err.put("remainingAttempts", e.getRemainingAttempts());
            sendJsonResponse(exchange, 401, err);
        } catch (OtpService.MaxAttemptsExceededException e) {
            sendJsonResponse(exchange, 429, JsonUtil.createErrorResponse(e.getMessage(), 429));
        } catch (Exception e) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse(e.getMessage(), 400));
        }
    }

    private void handleResetPassword(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);

        String email = (String) req.get("email");
        String otp = (String) req.get("otp");
        String newPassword = (String) req.get("newPassword");
        String confirmPassword = (String) req.get("confirmPassword");

        try {
            boolean success = passwordResetService.resetPassword(email, otp, newPassword, confirmPassword);
            if (success) {
                sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse(
                        "Your password has been reset successfully. Please log in with your new credentials.", null));
            } else {
                sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("Unable to reset password. Please try again.", 400));
            }
        } catch (AtmException e) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse(e.getMessage(), 400));
        } catch (Exception e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Password reset error: " + e.getMessage(), 500));
        }
    }

    private void handleSetPin(HttpExchange exchange) throws IOException {
        try {
            SessionManager.Session session = requireAuthentication(exchange);
            String body = readRequestBody(exchange);
            Map<String, Object> req = JsonUtil.parseJsonObject(body);
            String pin = (String) req.get("pin");

            if (pin == null || !pin.trim().matches("^\\d{4}$")) {
                sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("PIN must be exactly 4 numerical digits.", 400));
                return;
            }

            String pinHash = PasswordHasher.hashPin(pin.trim());
            accountRepository.updatePin(session.getAccountId(), pinHash);

            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("ATM Security PIN updated successfully.", null));
        } catch (UnauthorizedException e) {
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401));
        } catch (Exception e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Failed to update PIN: " + e.getMessage(), 500));
        }
    }

    // =========================================================================
    // 4. SESSION INTROSPECTION
    // =========================================================================

    private void handleSessionCheck(HttpExchange exchange) throws IOException {
        try {
            SessionManager.Session session = requireAuthentication(exchange);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("authenticated", true);
            data.put("userId", session.getUserId());
            data.put("email", session.getEmail());
            data.put("accountId", session.getAccountId());
            data.put("accountNumber", session.getAccountNumber());
            data.put("holderName", session.getHolderName());
            int failedPin = session.getPinFailedAttempts();
            data.put("pinFailedAttempts", failedPin);
            data.put("pinRemainingAttempts", Math.max(0, com.atm.service.AtmPinSecurityService.MAX_PIN_ATTEMPTS - failedPin));
            data.put("pinMaxAttempts", com.atm.service.AtmPinSecurityService.MAX_PIN_ATTEMPTS);

            String accNum = session.getAccountNumber();
            if (accNum != null && accNum.length() >= 4) {
                data.put("maskedAccount", "•••• •••• " + accNum.substring(accNum.length() - 4));
            } else {
                data.put("maskedAccount", "****");
            }

            // Retrieve current balance from DB
            if (session.getAccountId() != null) {
                try {
                    Optional<BankAccount> accOpt = accountRepository.findById(session.getAccountId());
                    accOpt.ifPresent(acc -> data.put("balance", acc.getBalance()));
                } catch (Exception ignored) {}
            }

            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Session active", data));
        } catch (UnauthorizedException e) {
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401));
        }
    }
}
