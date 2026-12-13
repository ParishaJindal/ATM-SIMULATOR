package com.atm.service;

import com.atm.exception.InvalidPinException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.LoginActivity;
import com.atm.model.SecurityEvent;
import com.atm.repository.AccountRepository;
import com.atm.repository.LoginActivityRepository;
import com.atm.repository.SecurityEventRepository;
import com.atm.util.PasswordHasher;
import com.atm.util.SessionManager;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Centralized ATM PIN Security Service for authenticated user sessions.
 * Enforces the strict 3-attempt ATM PIN limit, concurrency protection,
 * audit logging (ATM_PIN_FAILED / ATM_PIN_LOCKOUT), counter reset on success,
 * and immediate server-side session invalidation upon 3 consecutive failures.
 */
public class AtmPinSecurityService {

    public static final int MAX_PIN_ATTEMPTS = 3;
    public static final String EVENT_PIN_VERIFIED = "ATM_PIN_VERIFIED";
    public static final String EVENT_PIN_FAILED = "ATM_PIN_FAILED";
    public static final String EVENT_PIN_LOCKOUT = "ATM_PIN_LOCKOUT";

    public static final String MSG_TWO_REMAINING = "Incorrect ATM PIN. 2 attempts remaining.";
    public static final String MSG_ONE_REMAINING = "Incorrect ATM PIN. 1 attempt remaining.";
    public static final String MSG_LOGGED_OUT = "Maximum incorrect PIN attempts reached. For your security, you have been logged out.";

    private static final Logger LOGGER = Logger.getLogger(AtmPinSecurityService.class.getName());
    private static final Map<String, Object> sessionLocks = new ConcurrentHashMap<>();

    private final AccountRepository accountRepository;
    private final SecurityEventRepository securityEventRepository;
    private final LoginActivityRepository loginActivityRepository;

    public AtmPinSecurityService() {
        this(new AccountRepository(), new SecurityEventRepository(), new LoginActivityRepository());
    }

    public AtmPinSecurityService(AccountRepository accountRepository,
                                 SecurityEventRepository securityEventRepository,
                                 LoginActivityRepository loginActivityRepository) {
        this.accountRepository = accountRepository;
        this.securityEventRepository = securityEventRepository;
        this.loginActivityRepository = loginActivityRepository;
    }

    private Object getSessionLock(String sessionId) {
        return sessionLocks.computeIfAbsent(sessionId, k -> new Object());
    }

    /**
     * Verifies the candidate ATM PIN for an authenticated session under strict concurrency locking.
     * Resets the consecutive failure counter upon match.
     * Increments the counter, logs ATM_PIN_FAILED / ATM_PIN_LOCKOUT, and invalidates the session on the 3rd failure.
     */
    public void verifyPinForSession(SessionManager.Session session,
                                    BankAccount account,
                                    String rawPin,
                                    String operationName,
                                    String deviceInfo)
            throws UnauthorizedException, InvalidPinException, SQLException {

        if (session == null || session.getSessionId() == null) {
            throw new UnauthorizedException("Active authenticated session required.");
        }
        if (account == null) {
            throw new UnauthorizedException("Bank account could not be resolved for current session.");
        }

        String sessionId = session.getSessionId();

        synchronized (getSessionLock(sessionId)) {
            // Re-verify inside lock that the session has not already been invalidated by a concurrent request
            Optional<SessionManager.Session> liveOpt = SessionManager.getSession(sessionId);
            if (liveOpt.isEmpty()) {
                throw new UnauthorizedException("Session expired or invalid. Please login again.");
            }
            SessionManager.Session liveSession = liveOpt.get();

            if (liveSession.getAccountId() != null && !liveSession.getAccountId().equals(account.getAccountId())) {
                throw new UnauthorizedException("Unauthorized account access for active session.");
            }

            // Defensive guard if session already hit limit
            if (liveSession.getPinFailedAttempts() >= MAX_PIN_ATTEMPTS) {
                SessionManager.invalidate(sessionId);
                throw new InvalidPinException(MSG_LOGGED_OUT, 0, MAX_PIN_ATTEMPTS, MAX_PIN_ATTEMPTS, true);
            }

            Long eventUserId = liveSession.getUserId() != null
                    ? liveSession.getUserId()
                    : (account.getUserId() != null ? account.getUserId() : account.getAccountId());

            String op = (operationName != null && !operationName.isBlank()) ? operationName : "Protected Operation";
            String dev = (deviceInfo != null && !deviceInfo.isBlank())
                    ? deviceInfo
                    : (liveSession.getDeviceInfo() != null ? liveSession.getDeviceInfo() : "VaultX Portal");
            String maskedAcc = account.getMaskedAccountNumber();

            String candidate = (rawPin != null) ? rawPin.trim() : "";
            boolean validPin = PasswordHasher.verifyPin(candidate, account.getPinHash());

            if (validPin) {
                // Successful PIN verification: reset counter on both session and account
                if (liveSession.getPinFailedAttempts() > 0) {
                    SessionManager.updatePinFailedAttempts(liveSession, 0);
                }
                if (account.getFailedAttempts() > 0) {
                    account.setFailedAttempts(0);
                    accountRepository.updateFailedAttempts(account.getAccountId(), 0, AccountStatus.ACTIVE);
                }
                // Security Event Logging: ATM_PIN_VERIFIED (never stores entered PIN)
                recordSecurityEvent(
                        eventUserId,
                        EVENT_PIN_VERIFIED,
                        String.format(
                                "ATM PIN verified successfully for %s on Account %s (Account ID: %d, User ID: %s).",
                                op, maskedAcc, account.getAccountId(), String.valueOf(eventUserId)
                        ),
                        dev
                );
                return;
            }

            // Incorrect PIN entered
            int newAttempts = liveSession.getPinFailedAttempts() + 1;
            int remaining = Math.max(0, MAX_PIN_ATTEMPTS - newAttempts);

            SessionManager.updatePinFailedAttempts(liveSession, newAttempts);

            // Security Event Logging: ATM_PIN_FAILED (never stores entered PIN)
            recordSecurityEvent(
                    eventUserId,
                    EVENT_PIN_FAILED,
                    String.format(
                            "Incorrect ATM PIN entered during %s (Failed attempt %d of %d) for Account %s (Account ID: %d, User ID: %s).",
                            op, newAttempts, MAX_PIN_ATTEMPTS, maskedAcc, account.getAccountId(), String.valueOf(eventUserId)
                    ),
                    dev
            );

            if (newAttempts >= MAX_PIN_ATTEMPTS) {
                // Security Event Logging: ATM_PIN_LOCKOUT
                recordSecurityEvent(
                        eventUserId,
                        EVENT_PIN_LOCKOUT,
                        String.format(
                                "Maximum incorrect ATM PIN attempts (%d of %d) reached during %s for Account %s (Account ID: %d, User ID: %s). Authenticated session terminated automatically.",
                                newAttempts, MAX_PIN_ATTEMPTS, op, maskedAcc, account.getAccountId(), String.valueOf(eventUserId)
                        ),
                        dev
                );

                // Also record lockout event in login_activity
                try {
                    if (loginActivityRepository != null) {
                        loginActivityRepository.save(new LoginActivity(
                                null,
                                liveSession.getUserId(),
                                account.getAccountId(),
                                EVENT_PIN_LOCKOUT,
                                LocalDateTime.now(),
                                null,
                                dev,
                                liveSession.getIpAddress(),
                                "SESSION_TERMINATED"
                        ));
                    }
                } catch (Exception e) {
                    LOGGER.log(Level.WARNING, "Failed to save ATM_PIN_LOCKOUT login activity", e);
                }

                // Reset account-level failed_attempts so user can re-authenticate cleanly after forced logout
                try {
                    accountRepository.updateFailedAttempts(account.getAccountId(), 0, AccountStatus.ACTIVE);
                } catch (Exception e) {
                    LOGGER.log(Level.WARNING, "Failed to reset account failed attempts after session lockout", e);
                }

                // Immediately invalidate the server-side authenticated session
                SessionManager.invalidate(sessionId);

                throw new InvalidPinException(MSG_LOGGED_OUT, 0, newAttempts, MAX_PIN_ATTEMPTS, true);
            }

            // Update account failed attempts count for Security Center telemetry (while keeping ACTIVE)
            try {
                accountRepository.updateFailedAttempts(account.getAccountId(), newAttempts, AccountStatus.ACTIVE);
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Failed to sync account failed attempts telemetry", e);
            }

            String message = formatRemainingMessage(remaining);
            throw new InvalidPinException(message, remaining, newAttempts, MAX_PIN_ATTEMPTS, false);
        }
    }

    public static String formatRemainingMessage(int remaining) {
        if (remaining <= 0) {
            return MSG_LOGGED_OUT;
        }
        if (remaining == 1) {
            return MSG_ONE_REMAINING;
        }
        return "Incorrect ATM PIN. " + remaining + " attempts remaining.";
    }

    private void recordSecurityEvent(Long userId, String eventType, String description, String deviceInfo) {
        if (userId == null || securityEventRepository == null) return;
        try {
            securityEventRepository.save(new SecurityEvent(
                    null,
                    userId,
                    eventType,
                    description,
                    deviceInfo,
                    LocalDateTime.now()
            ));
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to persist security event: " + eventType, e);
        }
    }
}
