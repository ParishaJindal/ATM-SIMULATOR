package com.atm.service;

import com.atm.database.DatabaseConnection;
import com.atm.exception.AccountLockedException;
import com.atm.exception.AccountNotFoundException;
import com.atm.exception.AtmException;
import com.atm.exception.InvalidPinException;
import com.atm.exception.PinUpdateException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.UserRepository;
import com.atm.util.PasswordHasher;
import com.atm.util.PinValidator;
import com.atm.util.SessionManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Service encapsulating secure ATM PIN modification, rate-limiting,
 * cryptographic hashing, atomic JDBC updates, and audit notifications.
 *
 * Demonstrates: Encapsulation, Exception Handling, JDBC Transactions (ACID),
 * PreparedStatement, Thread-safe synchronization, and Brute-Force Lockout Defense.
 */
public class PinChangeService {

    private static final Logger LOGGER = Logger.getLogger(PinChangeService.class.getName());
    public static final int MAX_PIN_ATTEMPTS = 3;

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final AtmPinSecurityService atmPinSecurityService;

    // Per-account monitor locks preventing concurrent race conditions during PIN updates
    private static final Map<Long, Object> accountLocks = new ConcurrentHashMap<>();

    public PinChangeService() {
        this(new AccountRepository(), new UserRepository(), new EmailService(), new AtmPinSecurityService());
    }

    public PinChangeService(AccountRepository accountRepository, UserRepository userRepository, EmailService emailService) {
        this(accountRepository, userRepository, emailService, new AtmPinSecurityService());
    }

    public PinChangeService(AccountRepository accountRepository, UserRepository userRepository, EmailService emailService, AtmPinSecurityService atmPinSecurityService) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.atmPinSecurityService = atmPinSecurityService != null ? atmPinSecurityService : new AtmPinSecurityService();
    }

    private Object getAccountLock(Long accountId) {
        return accountLocks.computeIfAbsent(accountId, k -> new Object());
    }

    /**
     * Changes the ATM PIN for an authenticated user's account.
     * Enforces current PIN verification, lockout on 3 consecutive failures,
     * new PIN validation, weak PIN rejection, and atomic database persistence.
     *
     * @param accountId   Account ID belonging strictly to the authenticated user.
     * @param userId      User ID from the verified server-side session.
     * @param currentPin  Candidate current 4-digit PIN.
     * @param newPin      Proposed new 4-digit PIN.
     * @param confirmPin  Confirmation of proposed new PIN.
     * @throws AtmException If validation fails, current PIN is incorrect, or account is locked.
     * @throws SQLException If database update encounters an error.
     */
    public void changePin(Long accountId, Long userId, String currentPin, String newPin, String confirmPin)
            throws AtmException, SQLException {
        changePin(null, accountId, userId, currentPin, newPin, confirmPin, null);
    }

    public void changePin(SessionManager.Session session, Long accountId, Long userId,
                          String currentPin, String newPin, String confirmPin, String deviceInfo)
            throws AtmException, SQLException {

        // 1. Resolve Account ID from Session
        if (accountId == null && userId != null) {
            Optional<BankAccount> userAcc = accountRepository.findByUserId(userId);
            if (userAcc.isPresent()) {
                accountId = userAcc.get().getAccountId();
            }
        }

        if (accountId == null) {
            throw new PinUpdateException("Active bank account could not be found for authenticated session.", 401);
        }

        // 2. Validate Input Formats (String representation preserves leading zeros)
        PinValidator.validatePinFormat(currentPin, "Current ATM PIN");
        PinValidator.validatePinFormat(newPin, "New ATM PIN");
        PinValidator.validatePinFormat(confirmPin, "Confirmation PIN");

        String cleanCurrent = currentPin.trim();
        String cleanNew = newPin.trim();
        String cleanConfirm = confirmPin.trim();

        // 3. Validate Mismatch, Difference, and Security Constraints
        PinValidator.validatePinMatch(cleanNew, cleanConfirm);
        PinValidator.validatePinDifference(cleanCurrent, cleanNew);
        PinValidator.validateNewPinSecurity(cleanNew);

        // 4. Fetch Account & Verify Status under Thread Lock
        synchronized (getAccountLock(accountId)) {
            Optional<BankAccount> accOpt = accountRepository.findById(accountId);
            if (accOpt.isEmpty()) {
                throw new AccountNotFoundException("Bank account record not found in system.");
            }
            BankAccount account = accOpt.get();

            // Check if account is locked
            if (account.getAccountStatus() == AccountStatus.LOCKED) {
                throw new AccountLockedException("Your account is currently LOCKED due to security limits. Please contact customer support.");
            } else if (account.getAccountStatus() != AccountStatus.ACTIVE) {
                throw new AccountLockedException("Your account is currently " + account.getAccountStatus() + ".");
            }

            // 5. Verify Current PIN Hash in Constant Time
            if (session != null) {
                atmPinSecurityService.verifyPinForSession(session, account, cleanCurrent, "Change ATM PIN", deviceInfo);
            } else {
                boolean validCurrent = PasswordHasher.verifyPin(cleanCurrent, account.getPinHash());
                if (!validCurrent) {
                    int newAttempts = account.getFailedAttempts() + 1;
                    if (newAttempts >= MAX_PIN_ATTEMPTS) {
                        accountRepository.updateFailedAttempts(accountId, newAttempts, AccountStatus.LOCKED);
                        throw new AccountLockedException("Incorrect current PIN. Maximum failed attempts (3) exceeded. Your account has been LOCKED.");
                    } else {
                        accountRepository.updateFailedAttempts(accountId, newAttempts, AccountStatus.ACTIVE);
                        int remaining = MAX_PIN_ATTEMPTS - newAttempts;
                        throw new InvalidPinException(AtmPinSecurityService.formatRemainingMessage(remaining), remaining, newAttempts, false);
                    }
                }
            }

            // 6. Current PIN verified: Perform Atomic JDBC Update
            Connection conn = null;
            try {
                conn = DatabaseConnection.getConnection();
                conn.setAutoCommit(false); // Begin ACID Transaction

                // Hash new PIN with cryptographically secure random salt
                String newPinHash = PasswordHasher.hashPin(cleanNew);

                // Update PIN hash, reset failed attempts, ensure ACTIVE status
                String sql = "UPDATE accounts SET pin_hash = ?, failed_attempts = 0, account_status = 'ACTIVE' WHERE account_id = ?";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setString(1, newPinHash);
                    ps.setLong(2, accountId);
                    int rows = ps.executeUpdate();
                    if (rows == 0) {
                        throw new PinUpdateException("Account record could not be updated in persistent store.");
                    }
                }

                // Commit Transaction
                conn.commit();
                LOGGER.info("ATM PIN updated successfully for Account ID: " + accountId);

                if (userId != null) {
                    try {
                        new com.atm.repository.SecurityEventRepository().save(new com.atm.model.SecurityEvent(
                                null, userId, "PIN_CHANGED", "ATM PIN was changed successfully", "ATM Terminal/Web", java.time.LocalDateTime.now()));
                    } catch (Exception ignored) {}
                }

            } catch (Exception ex) {
                if (conn != null) {
                    try {
                        conn.rollback();
                    } catch (Exception ignored) {}
                }
                if (ex instanceof AtmException) {
                    throw (AtmException) ex;
                }
                throw new PinUpdateException("Database error updating PIN: " + ex.getMessage(), ex);
            } finally {
                if (conn != null) {
                    try {
                        conn.setAutoCommit(true);
                        conn.close();
                    } catch (SQLException ignored) {}
                }
            }

            // 7. Dispatch Security Alert Email Notification (Optional)
            sendSecurityNotification(userId, account);
        }
    }

    private void sendSecurityNotification(Long userId, BankAccount account) {
        try {
            String recipientEmail = null;
            String recipientName = account.getHolderName();

            if (userId != null) {
                Optional<User> userOpt = userRepository.findById(userId);
                if (userOpt.isPresent()) {
                    recipientEmail = userOpt.get().getEmail();
                    recipientName = userOpt.get().getFullName();
                }
            }

            if (recipientEmail != null && !recipientEmail.trim().isEmpty()) {
                emailService.sendPinChangeNotification(recipientEmail, recipientName);
            }
        } catch (Exception e) {
            // Notification failures do not invalidate the successful PIN change
            LOGGER.warning("Could not dispatch PIN change email notification: " + e.getMessage());
        }
    }
}

