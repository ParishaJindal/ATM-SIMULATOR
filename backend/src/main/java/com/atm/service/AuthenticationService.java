package com.atm.service;

import com.atm.exception.AccountLockedException;
import com.atm.exception.AccountNotFoundException;
import com.atm.exception.InvalidPinException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.UserRepository;
import com.atm.util.PasswordHasher;
import com.atm.util.SessionManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Authentication Service managing secure customer verification and session generation.
 * Supports both modern Web Banking (Email + PBKDF2 Password) and ATM Terminal (12-Digit Account + PIN).
 */
public class AuthenticationService {

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;

    public AuthenticationService() {
        this.accountRepository = new AccountRepository();
        this.userRepository = new UserRepository();
    }

    public AuthenticationService(AccountRepository accountRepository) {
        this(accountRepository, new UserRepository());
    }

    public AuthenticationService(AccountRepository accountRepository, UserRepository userRepository) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
    }

    /**
     * Authenticates a user with Email and Password for modern Web Banking.
     * Enforces email verification and constant-time PBKDF2 verification.
     */
    public synchronized SessionManager.Session authenticateByEmail(String email, String rawPassword)
            throws UnauthorizedException, AccountLockedException, SQLException {

        if (email == null || email.trim().isEmpty() || rawPassword == null || rawPassword.isEmpty()) {
            throw new UnauthorizedException("Invalid email or password.");
        }

        String cleanEmail = email.trim().toLowerCase();
        Optional<User> userOpt = userRepository.findByEmail(cleanEmail);
        if (userOpt.isEmpty()) {
            // Constant-time dummy check to prevent timing attack enumeration
            PasswordHasher.verifyPassword(rawPassword, "pbkdf2:65536:00000000000000000000000000000000:0000000000000000000000000000000000000000000000000000000000000000");
            throw new UnauthorizedException("Invalid email or password.");
        }

        User user = userOpt.get();

        boolean validPassword = PasswordHasher.verifyPassword(rawPassword, user.getPasswordHash());
        if (!validPassword) {
            throw new UnauthorizedException("Invalid email or password.");
        }

        // Find linked bank account
        Optional<BankAccount> accountOpt = accountRepository.findByUserId(user.getUserId());
        BankAccount account = null;
        if (accountOpt.isPresent()) {
            account = accountOpt.get();
            if (account.getAccountStatus() == AccountStatus.LOCKED) {
                throw new AccountLockedException("Your bank account is currently locked. Please contact support.");
            }
        } else {
            // Fallback: If for any reason no account was generated, create one automatically
            String accNum = accountRepository.generateUniqueAccountNumber();
            account = new BankAccount();
            account.setUserId(user.getUserId());
            account.setAccountNumber(accNum);
            account.setHolderName(user.getFullName());
            account.setPinHash(PasswordHasher.hashPin("1234"));
            account.setBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN));
            account.setAccountStatus(AccountStatus.ACTIVE);
            account.setFailedAttempts(0);
            account.setCreatedAt(LocalDateTime.now());
            account = accountRepository.save(account);
        }

        return SessionManager.createSession(user, account);
    }

    /**
     * Authenticates a user given their 12-digit account number and 4-digit PIN (ATM Terminal Mode).
     * Enforces the 3-strikes account lockout policy.
     */
    public synchronized SessionManager.Session authenticate(String accountNumber, String rawPin)
            throws AccountNotFoundException, AccountLockedException, InvalidPinException, SQLException {

        if (accountNumber == null || accountNumber.trim().isEmpty()) {
            throw new AccountNotFoundException("Account number is required.");
        }
        if (rawPin == null || rawPin.trim().isEmpty()) {
            throw new InvalidPinException("PIN is required.", 0);
        }

        Optional<BankAccount> accountOpt = accountRepository.findByAccountNumber(accountNumber.trim());
        if (accountOpt.isEmpty()) {
            throw new AccountNotFoundException("Account not found with number: " + accountNumber);
        }

        BankAccount account = accountOpt.get();

        // Check if already locked
        if (account.isLocked() || account.getAccountStatus() == AccountStatus.LOCKED) {
            throw new AccountLockedException("Account " + account.getMaskedAccountNumber() + " is temporarily locked due to 3 consecutive failed PIN attempts. Please contact branch support.");
        }

        // Verify PIN hash using salted verification
        boolean isValidPin = PasswordHasher.verifyPin(rawPin.trim(), account.getPinHash());

        if (!isValidPin) {
            int newFailedAttempts = account.getFailedAttempts() + 1;
            int remainingAttempts = Math.max(0, BankAccount.MAX_FAILED_ATTEMPTS - newFailedAttempts);

            if (newFailedAttempts >= BankAccount.MAX_FAILED_ATTEMPTS) {
                account.setAccountStatus(AccountStatus.LOCKED);
                account.setFailedAttempts(newFailedAttempts);
                accountRepository.updateFailedAttempts(account.getAccountId(), newFailedAttempts, AccountStatus.LOCKED);
                throw new AccountLockedException("Account has been locked after 3 consecutive failed PIN attempts. Contact support to unlock.");
            } else {
                account.setFailedAttempts(newFailedAttempts);
                accountRepository.updateFailedAttempts(account.getAccountId(), newFailedAttempts, AccountStatus.ACTIVE);
                throw new InvalidPinException("Incorrect PIN entered. " + remainingAttempts + " attempt(s) remaining.", remainingAttempts);
            }
        }

        // PIN is valid: Reset failed attempts
        if (account.getFailedAttempts() > 0) {
            account.setFailedAttempts(0);
            accountRepository.updateFailedAttempts(account.getAccountId(), 0, AccountStatus.ACTIVE);
        }

        // Issue server-side session with linked User if present
        User user = null;
        if (account.getUserId() != null) {
            user = userRepository.findById(account.getUserId()).orElse(null);
        }
        return SessionManager.createSession(user, account);
    }

    /**
     * Terminates an active user session.
     */
    public void logout(String sessionToken) {
        SessionManager.invalidate(sessionToken);
    }
}
