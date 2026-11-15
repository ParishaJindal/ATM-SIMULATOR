package com.atm.service;

import com.atm.exception.AtmException;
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
import com.atm.util.SessionManager;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Service orchestrating the VaultX Account Security Center.
 * Handles security postures, session tracking & revocation, login audit trails,
 * and security activity logs.
 */
public class SecurityCenterService {

    private static final Logger LOGGER = Logger.getLogger(SecurityCenterService.class.getName());
    private static final DateTimeFormatter DISPLAY_FORMATTER = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a");

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final LoginActivityRepository loginActivityRepository;
    private final SecurityEventRepository securityEventRepository;
    private final UserSessionRepository userSessionRepository;

    public SecurityCenterService() {
        this.accountRepository = new AccountRepository();
        this.userRepository = new UserRepository();
        this.loginActivityRepository = new LoginActivityRepository();
        this.securityEventRepository = new SecurityEventRepository();
        this.userSessionRepository = new UserSessionRepository();
    }

    public SecurityCenterService(AccountRepository accountRepository,
                                 UserRepository userRepository,
                                 LoginActivityRepository loginActivityRepository,
                                 SecurityEventRepository securityEventRepository,
                                 UserSessionRepository userSessionRepository) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.loginActivityRepository = loginActivityRepository;
        this.securityEventRepository = securityEventRepository;
        this.userSessionRepository = userSessionRepository;
    }

    /**
     * Resolves the 5 summary metrics for the Account Security Center overview.
     */
    public SecurityOverview getSecurityOverview(Long userId, Long accountId) throws SQLException {
        SecurityOverview overview = new SecurityOverview();

        // 1. Account Status
        Optional<BankAccount> accOpt = Optional.empty();
        if (accountId != null) {
            accOpt = accountRepository.findById(accountId);
        } else if (userId != null) {
            accOpt = accountRepository.findByUserId(userId);
        }

        if (accOpt.isPresent()) {
            BankAccount acc = accOpt.get();
            AccountStatus st = acc.getAccountStatus();
            overview.setAccountStatus(st != null ? st.name() : "ACTIVE");
            overview.setLocked(st == AccountStatus.LOCKED || acc.isLocked());
            overview.setRecentFailedAttempts(acc.getFailedAttempts());
            overview.setLockoutRemainingSeconds(overview.isLocked() ? 1800 : 0);
        } else {
            overview.setAccountStatus("ACTIVE");
            overview.setLocked(false);
            overview.setRecentFailedAttempts(0);
        }

        // 2. Email Verification Status
        Optional<User> userOpt = Optional.empty();
        if (userId != null) {
            userOpt = userRepository.findById(userId);
        }
        if (userOpt.isPresent()) {
            User u = userOpt.get();
            overview.setEmailVerified(u.isEmailVerified());
            overview.setEmail(u.getEmail());
        } else {
            overview.setEmailVerified(false);
            overview.setEmail("");
        }

        // 3. Last Successful Login
        if (userId != null) {
            Optional<LoginActivity> lastLoginOpt = loginActivityRepository.findLatestSuccessfulLogin(userId);
            if (lastLoginOpt.isPresent()) {
                LoginActivity act = lastLoginOpt.get();
                if (act.getEventTime() != null) {
                    overview.setLastLoginTime(act.getEventTime().format(DISPLAY_FORMATTER));
                } else {
                    overview.setLastLoginTime("Recently");
                }
                String dev = act.getDeviceInfo() != null ? act.getDeviceInfo() : "Web Browser";
                if (act.getBrowserInfo() != null && !act.getBrowserInfo().isEmpty()) {
                    dev = act.getBrowserInfo() + " (" + dev + ")";
                }
                overview.setLastLoginDevice(dev);
            } else {
                overview.setLastLoginTime("Current Session");
                overview.setLastLoginDevice("This Browser");
            }
        }

        // 4. Active Sessions Count
        if (userId != null) {
            int count = userSessionRepository.countActiveByUserId(userId);
            if (count == 0) {
                count = SessionManager.getActiveSessionCountForUser(userId);
            }
            overview.setActiveSessionCount(Math.max(1, count));
        } else {
            overview.setActiveSessionCount(1);
        }

        // 5. Failed Login Attempts in last 30 days
        if (userId != null) {
            LocalDateTime thirtyDaysAgo = LocalDateTime.now().minusDays(30);
            int failedCount = loginActivityRepository.countFailedAttemptsSince(userId, thirtyDaysAgo);
            overview.setFailedLoginAttempts30Days(failedCount);

            Optional<LoginActivity> lastFailedOpt = loginActivityRepository.findLatestFailedAttempt(userId);
            if (lastFailedOpt.isPresent() && lastFailedOpt.get().getEventTime() != null) {
                overview.setLastFailedAttemptTime(lastFailedOpt.get().getEventTime().format(DISPLAY_FORMATTER));
            } else {
                overview.setLastFailedAttemptTime("None recorded");
            }
        } else {
            overview.setFailedLoginAttempts30Days(0);
            overview.setLastFailedAttemptTime("None recorded");
        }

        return overview;
    }

    /**
     * Retrieves chronological login activities for the authenticated user.
     */
    public List<LoginActivity> getRecentLoginActivity(Long userId, int limit, int offset) throws SQLException {
        if (userId == null) {
            return new ArrayList<>();
        }
        return loginActivityRepository.findByUserId(userId, limit, offset);
    }

    /**
     * Retrieves active sessions for the user, tagging the requesting session with isCurrentSession = true.
     * Never exposes raw session tokens.
     */
    public List<UserSession> getActiveSessions(Long userId, String currentSessionToken) throws SQLException {
        if (userId == null) {
            return new ArrayList<>();
        }

        String currentHashedToken = SessionManager.hashToken(currentSessionToken);
        List<UserSession> dbSessions = userSessionRepository.findActiveByUserId(userId);

        boolean currentMarked = false;
        List<UserSession> safeSessions = new ArrayList<>();

        for (UserSession s : dbSessions) {
            boolean isCurrent = s.getSessionId() != null && s.getSessionId().equals(currentHashedToken);
            if (isCurrent) currentMarked = true;

            // Strip sensitive session token hash before sending to client
            UserSession clean = new UserSession(
                    null,
                    s.getPublicId(),
                    s.getUserId(),
                    s.getAccountId(),
                    s.getDeviceInfo(),
                    s.getIpAddress(),
                    s.getCreatedAt(),
                    s.getLastActivityAt(),
                    s.getExpiresAt(),
                    s.isRevoked()
            );
            clean.setCurrentSession(isCurrent);
            safeSessions.add(clean);
        }

        // If the current session was newly created and hasn't flushed to DB yet, synthesize it
        if (!currentMarked && currentSessionToken != null) {
            Optional<SessionManager.Session> sessOpt = SessionManager.getSession(currentSessionToken);
            if (sessOpt.isPresent()) {
                SessionManager.Session s = sessOpt.get();
                UserSession cur = new UserSession();
                cur.setPublicId(s.getPublicId());
                cur.setUserId(s.getUserId());
                cur.setAccountId(s.getAccountId());
                cur.setDeviceInfo(s.getDeviceInfo() != null ? s.getDeviceInfo() : "Current Browser");
                cur.setIpAddress(s.getIpAddress() != null ? s.getIpAddress() : "127.0.0.1");
                cur.setCreatedAt(LocalDateTime.now());
                cur.setLastActivityAt(LocalDateTime.now());
                cur.setCurrentSession(true);
                safeSessions.add(0, cur);
            }
        }

        return safeSessions;
    }

    /**
     * Retrieves chronological security audit events for the authenticated user.
     */
    public List<SecurityEvent> getSecurityEvents(Long userId, int limit) throws SQLException {
        if (userId == null) {
            return new ArrayList<>();
        }
        return securityEventRepository.findByUserId(userId, limit);
    }

    /**
     * Revokes a specific session identified by its unguessable publicId.
     * Prevents cross-user revocation by strictly verifying ownership.
     */
    public boolean revokeSession(Long userId, String publicId, String currentSessionToken) throws SQLException, AtmException {
        if (userId == null || publicId == null || publicId.trim().isEmpty()) {
            throw new AtmException("Invalid session revocation parameters.", 400);
        }

        boolean revoked = SessionManager.invalidateByPublicId(publicId.trim(), userId);
        if (revoked) {
            recordSecurityEvent(userId, "SESSION_REVOKED", "Revoked active session (" + publicId + ")", "Security Center");
        }
        return revoked;
    }

    /**
     * Terminates all other active sessions for the user, keeping only the current one alive.
     */
    public int logoutOtherSessions(Long userId, String currentSessionToken) throws SQLException, AtmException {
        if (userId == null || currentSessionToken == null) {
            throw new AtmException("Active session required to log out other devices.", 401);
        }

        SessionManager.invalidateOtherSessionsForUser(userId, currentSessionToken);
        recordSecurityEvent(userId, "LOGOUT_OTHERS", "Revoked all other active device sessions", "Security Center");
        return 1;
    }

    /**
     * Terminates all active sessions for the user across every device.
     */
    public void logoutAllSessions(Long userId) throws SQLException {
        if (userId == null) return;

        SessionManager.invalidateByUserId(userId);
        recordSecurityEvent(userId, "LOGOUT_ALL", "Logged out from all devices and sessions", "Security Center");
    }

    /**
     * Helper to write an audit trail event.
     */
    public void recordSecurityEvent(Long userId, String eventType, String description, String deviceInfo) {
        if (userId == null) return;
        try {
            SecurityEvent ev = new SecurityEvent(null, userId, eventType, description, deviceInfo, LocalDateTime.now());
            securityEventRepository.save(ev);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to log security event: " + eventType, e);
        }
    }
}

