package com.atm.util;

import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.model.UserSession;
import com.atm.repository.UserSessionRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Server-side session manager providing secure, stateful session handling.
 * Demonstrates: Collections Framework (ConcurrentHashMap, Iterator), Multithreading safety,
 * Secure Cookie management (HttpOnly, SameSite), session eviction, and database-backed session synchronization.
 */
public class SessionManager {

    private static final Logger LOGGER = Logger.getLogger(SessionManager.class.getName());
    public static final String COOKIE_NAME = "ATM_SESSION_ID";
    private static final long SESSION_EXPIRY_SECONDS = 1800; // 30 minutes
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final UserSessionRepository userSessionRepository = new UserSessionRepository();

    /**
     * Inner class representing an active user session.
     */
    public static class Session {
        private final String sessionId;
        private final String publicId;
        private final Long userId;
        private final String email;
        private final Long accountId;
        private final String accountNumber;
        private volatile String holderName;
        private volatile String deviceInfo;
        private volatile String ipAddress;
        private final Instant createdAt;
        private volatile Instant lastAccessedAt;
        private volatile int pinFailedAttempts;

        public Session(String sessionId, String publicId, Long userId, String email, Long accountId,
                       String accountNumber, String holderName, String deviceInfo, String ipAddress) {
            this.sessionId = sessionId;
            this.publicId = (publicId != null && !publicId.trim().isEmpty()) ? publicId : UUID.randomUUID().toString();
            this.userId = userId;
            this.email = email;
            this.accountId = accountId;
            this.accountNumber = accountNumber;
            this.holderName = holderName;
            this.deviceInfo = (deviceInfo != null && !deviceInfo.trim().isEmpty()) ? deviceInfo : "Standard Device";
            this.ipAddress = (ipAddress != null && !ipAddress.trim().isEmpty()) ? ipAddress : "127.0.0.1";
            this.createdAt = Instant.now();
            this.lastAccessedAt = Instant.now();
        }

        public Session(String sessionId, Long userId, String email, Long accountId, String accountNumber, String holderName) {
            this(sessionId, UUID.randomUUID().toString(), userId, email, accountId, accountNumber, holderName, "Standard Device", "127.0.0.1");
        }

        public String getSessionId() {
            return sessionId;
        }

        public String getPublicId() {
            return publicId;
        }

        public Long getUserId() {
            return userId;
        }

        public String getEmail() {
            return email;
        }

        public Long getAccountId() {
            return accountId;
        }

        public String getAccountNumber() {
            return accountNumber;
        }

        public String getHolderName() {
            return holderName;
        }

        public void setHolderName(String holderName) {
            this.holderName = holderName;
        }

        public String getDeviceInfo() {
            return deviceInfo;
        }

        public void setDeviceInfo(String deviceInfo) {
            this.deviceInfo = deviceInfo;
        }

        public String getIpAddress() {
            return ipAddress;
        }

        public void setIpAddress(String ipAddress) {
            this.ipAddress = ipAddress;
        }

        public Instant getCreatedAt() {
            return createdAt;
        }

        public Instant getLastAccessedAt() {
            return lastAccessedAt;
        }

        public void touch() {
            this.lastAccessedAt = Instant.now();
        }

        public boolean isExpired() {
            return Instant.now().isAfter(lastAccessedAt.plusSeconds(SESSION_EXPIRY_SECONDS));
        }

        public int getPinFailedAttempts() {
            return pinFailedAttempts;
        }

        public void setPinFailedAttempts(int pinFailedAttempts) {
            this.pinFailedAttempts = Math.max(0, pinFailedAttempts);
        }
    }

    // Thread-safe session store demonstrating HashMap / ConcurrentHashMap
    private static final Map<String, Session> sessions = new ConcurrentHashMap<>();

    /**
     * Generates a cryptographically strong 256-bit random session token.
     */
    private static String generateSessionToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /**
     * Computes a SHA-256 hash of the session token so that raw tokens are never
     * exposed in the database or server logs.
     */
    public static String hashToken(String token) {
        if (token == null || token.trim().isEmpty()) {
            return "";
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(token.trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            return token.trim();
        }
    }

    /**
     * Creates and stores a new authenticated session for a bank account.
     */
    public static Session createSession(BankAccount account) {
        return createSession(null, account, "Standard Device", "127.0.0.1");
    }

    /**
     * Creates and stores a new authenticated session for both User and BankAccount.
     */
    public static Session createSession(User user, BankAccount account) {
        return createSession(user, account, "Standard Device", "127.0.0.1");
    }

    /**
     * Creates, memory-caches, and persists a new authenticated session with device/IP tracking.
     */
    public static Session createSession(User user, BankAccount account, String deviceInfo, String ipAddress) {
        cleanExpiredSessions();
        String token = generateSessionToken();
        String publicId = UUID.randomUUID().toString();
        Long accId = (account != null) ? account.getAccountId() : null;
        String accNum = (account != null) ? account.getAccountNumber() : null;
        String holder = (account != null) ? account.getHolderName() : (user != null ? user.getFullName() : "Customer");
        Long uId = (user != null) ? user.getUserId() : (account != null ? account.getUserId() : null);
        String mail = (user != null) ? user.getEmail() : null;

        Session session = new Session(token, publicId, uId, mail, accId, accNum, holder, deviceInfo, ipAddress);
        sessions.put(token, session);

        // Persist to user_sessions table
        if (uId != null) {
            try {
                UserSession us = new UserSession();
                us.setSessionId(hashToken(token));
                us.setPublicId(publicId);
                us.setUserId(uId);
                us.setAccountId(accId);
                us.setDeviceInfo(session.getDeviceInfo());
                us.setIpAddress(session.getIpAddress());
                us.setCreatedAt(LocalDateTime.now());
                us.setLastActivityAt(LocalDateTime.now());
                us.setExpiresAt(LocalDateTime.now().plusSeconds(SESSION_EXPIRY_SECONDS));
                us.setRevoked(false);
                us.setPinFailedAttempts(0);
                userSessionRepository.save(us);
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Failed to persist session to database", e);
            }
        }

        return session;
    }

    /**
     * Retrieves an active session, extending its lifetime if valid.
     */
    public static Optional<Session> getSession(String token) {
        if (token == null || token.trim().isEmpty()) {
            return Optional.empty();
        }
        Session session = sessions.get(token);
        if (session != null) {
            if (session.isExpired()) {
                sessions.remove(token);
                try {
                    userSessionRepository.revokeBySessionId(hashToken(token));
                } catch (Exception ignored) {}
                return Optional.empty();
            }
            session.touch();
            try {
                userSessionRepository.updateLastActivity(hashToken(token), LocalDateTime.now());
            } catch (Exception ignored) {}
            return Optional.of(session);
        }

        // Database fallback check (if server restarted or multi-instance)
        try {
            Optional<UserSession> dbSessionOpt = userSessionRepository.findBySessionId(hashToken(token));
            if (dbSessionOpt.isPresent()) {
                UserSession dbSession = dbSessionOpt.get();
                if (!dbSession.isRevoked() && dbSession.getExpiresAt() != null &&
                        dbSession.getExpiresAt().isAfter(LocalDateTime.now())) {
                    Session hydrated = new Session(token, dbSession.getPublicId(), dbSession.getUserId(),
                            null, dbSession.getAccountId(), null, "User", dbSession.getDeviceInfo(), dbSession.getIpAddress());
                    hydrated.setPinFailedAttempts(dbSession.getPinFailedAttempts());
                    sessions.put(token, hydrated);
                    hydrated.touch();
                    userSessionRepository.updateLastActivity(hashToken(token), LocalDateTime.now());
                    return Optional.of(hydrated);
                }
            }
        } catch (Exception ignored) {}

        return Optional.empty();
    }

    /**
     * Updates the failed ATM PIN attempts counter on both the in-memory session and DB record.
     */
    public static void updatePinFailedAttempts(Session session, int attempts) {
        if (session == null) return;
        int sanitized = Math.max(0, attempts);
        session.setPinFailedAttempts(sanitized);
        if (session.getSessionId() != null) {
            try {
                userSessionRepository.updatePinFailedAttempts(hashToken(session.getSessionId()), sanitized);
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Failed to persist pin_failed_attempts in DB", e);
            }
        }
    }

    /**
     * Invalidates an existing session (used during logout).
     */
    public static void invalidate(String token) {
        if (token != null) {
            sessions.remove(token);
            try {
                userSessionRepository.revokeBySessionId(hashToken(token));
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Failed to mark session as revoked in DB", e);
            }
        }
    }

    /**
     * Invalidates a session by its opaque publicId (for targeted session revocation).
     */
    public static boolean invalidateByPublicId(String publicId, Long userId) {
        if (publicId == null || userId == null) return false;

        // Remove from in-memory cache if present
        sessions.entrySet().removeIf(entry -> {
            Session s = entry.getValue();
            return publicId.equals(s.getPublicId()) && userId.equals(s.getUserId());
        });

        // Revoke in database
        try {
            return userSessionRepository.revokeByPublicId(publicId, userId);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to revoke session by publicId", e);
            return false;
        }
    }

    /**
     * Invalidates all active sessions for a given account or user ID.
     */
    public static void invalidateByAccountId(Long id) {
        if (id == null) return;
        sessions.entrySet().removeIf(entry -> {
            Session s = entry.getValue();
            return (s.getAccountId() != null && s.getAccountId().equals(id)) ||
                   (s.getUserId() != null && s.getUserId().equals(id));
        });
    }

    /**
     * Invalidates all active sessions for a given user ID (Log out from all devices).
     */
    public static void invalidateByUserId(Long userId) {
        if (userId == null) return;
        sessions.entrySet().removeIf(entry -> {
            Session s = entry.getValue();
            return s.getUserId() != null && s.getUserId().equals(userId);
        });
        try {
            userSessionRepository.revokeAllForUser(userId);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to revoke all sessions for user in DB", e);
        }
    }

    /**
     * Invalidates other active sessions for a given user ID, keeping the specified current session intact.
     */
    public static void invalidateOtherSessionsForUser(Long userId, String currentSessionToken) {
        if (userId == null) return;
        sessions.entrySet().removeIf(entry -> {
            Session s = entry.getValue();
            return s.getUserId() != null && s.getUserId().equals(userId) && !s.getSessionId().equals(currentSessionToken);
        });
        try {
            userSessionRepository.revokeAllExcept(userId, hashToken(currentSessionToken));
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to revoke other sessions in DB", e);
        }
    }

    /**
     * Returns the count of currently active (non-expired and non-revoked) sessions for a user ID.
     */
    public static int getActiveSessionCountForUser(Long userId) {
        if (userId == null) return 1;
        cleanExpiredSessions();
        try {
            int dbCount = userSessionRepository.countActiveByUserId(userId);
            if (dbCount > 0) return dbCount;
        } catch (Exception ignored) {}

        int count = 0;
        for (Session s : sessions.values()) {
            if (userId.equals(s.getUserId()) && !s.isExpired()) {
                count++;
            }
        }
        return Math.max(1, count);
    }

    /**
     * Periodic cleanup of expired sessions demonstrating Collection Iterator traversal.
     */
    public static void cleanExpiredSessions() {
        Iterator<Map.Entry<String, Session>> iterator = sessions.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Session> entry = iterator.next();
            if (entry.getValue().isExpired()) {
                String token = entry.getKey();
                iterator.remove();
                try {
                    userSessionRepository.revokeBySessionId(hashToken(token));
                } catch (Exception ignored) {}
            }
        }
    }

    /**
     * Formats an HTTP Set-Cookie header with security attributes (HttpOnly, SameSite=Lax, Path=/).
     */
    public static String buildCookieHeader(String sessionId, boolean invalidate) {
        return buildCookieHeader(sessionId, invalidate, false);
    }

    public static String buildCookieHeader(String sessionId, boolean invalidate, boolean secure) {
        StringBuilder sb = new StringBuilder();
        if (invalidate) {
            sb.append(COOKIE_NAME).append("=deleted; Path=/; Max-Age=0; HttpOnly; SameSite=Lax");
        } else {
            sb.append(COOKIE_NAME).append("=").append(sessionId)
              .append("; Path=/; Max-Age=").append(SESSION_EXPIRY_SECONDS)
              .append("; HttpOnly; SameSite=Lax");
        }
        if (secure) {
            sb.append("; Secure");
        }
        return sb.toString();
    }

    /**
     * Extracts the session ID from an HTTP Cookie header string.
     */
    public static String extractSessionIdFromCookie(String cookieHeader) {
        if (cookieHeader == null || cookieHeader.trim().isEmpty()) {
            return null;
        }
        String[] cookies = cookieHeader.split(";");
        for (String c : cookies) {
            String trimmed = c.trim();
            if (trimmed.startsWith(COOKIE_NAME + "=")) {
                return trimmed.substring((COOKIE_NAME + "=").length()).trim();
            }
        }
        return null;
    }
}
