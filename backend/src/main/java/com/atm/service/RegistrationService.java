package com.atm.service;

import com.atm.exception.AtmException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.UserRepository;
import com.atm.util.PasswordHasher;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Service managing direct user registration, validation, and atomic bank account creation.
 * Streamlined registration without email OTP requirements.
 */
public class RegistrationService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final OtpService otpService;

    public RegistrationService() {
        this.userRepository = new UserRepository();
        this.accountRepository = new AccountRepository();
        this.otpService = new OtpService();
    }

    public RegistrationService(UserRepository userRepository, AccountRepository accountRepository) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.otpService = new OtpService();
    }

    public RegistrationService(UserRepository userRepository, AccountRepository accountRepository, OtpService otpService) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.otpService = otpService;
    }

    /**
     * Registers a new user directly without requiring email OTP verification.
     * Atomically creates the User and an active simulated BankAccount.
     */
    public synchronized BankAccount registerUser(String fullName, String email, String password, String confirmPassword) throws Exception {
        return registerUser(fullName, email, null, password, confirmPassword);
    }

    /**
     * Registers a new user with mobile number and initial simulated bank account.
     */
    public synchronized BankAccount registerUser(String fullName, String email, String phone, String password, String confirmPassword) throws Exception {
        // 1. Validation
        if (fullName == null || fullName.trim().isEmpty()) {
            throw new AtmException("Full name is required.");
        }
        if (email == null || email.trim().isEmpty() || !EMAIL_PATTERN.matcher(email.trim()).matches()) {
            throw new AtmException("A valid email address is required.");
        }
        if (password == null || password.length() < 8) {
            throw new AtmException("Password must be at least 8 characters long.");
        }
        if (!password.equals(confirmPassword)) {
            throw new AtmException("Password and confirmation password do not match.");
        }

        String normalizedPhone = null;
        if (phone != null && !phone.trim().isEmpty()) {
            if (!com.atm.util.PhoneValidator.isValidIndianMobile(phone)) {
                throw new AtmException("Invalid mobile number. Please enter a valid 10-digit Indian phone number (e.g. 9876543210 or +91 9876543210).");
            }
            normalizedPhone = com.atm.util.PhoneValidator.normalizeIndianMobile(phone);
        }

        String cleanEmail = email.trim().toLowerCase();

        // 2. Duplicate Check
        Optional<User> existingUserOpt = userRepository.findByEmail(cleanEmail);
        if (existingUserOpt.isPresent()) {
            User existing = existingUserOpt.get();
            // If user already has an active bank account, reject duplicate
            Optional<BankAccount> existingAcc = accountRepository.findByUserId(existing.getUserId());
            if (existingAcc.isPresent()) {
                throw new AtmException("An account with this email address is already registered. Please log in.");
            }
            // User existed without account: update details and attach account
            String passwordHash = PasswordHasher.hashPassword(password);
            userRepository.updatePassword(existing.getUserId(), passwordHash);
            if (normalizedPhone != null) {
                userRepository.updatePhoneAndVerify(existing.getUserId(), normalizedPhone, false);
            }

            String accNum = accountRepository.generateUniqueAccountNumber();
            BankAccount account = new BankAccount();
            account.setUserId(existing.getUserId());
            account.setAccountNumber(accNum);
            account.setHolderName(fullName.trim());
            account.setPinHash(PasswordHasher.hashPin("1234"));
            account.setBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN));
            account.setAccountStatus(AccountStatus.ACTIVE);
            account.setFailedAttempts(0);
            account.setCreatedAt(LocalDateTime.now());
            return accountRepository.save(account);
        }

        // 3. Atomic JDBC Transaction for new user registration & bank account creation
        String passwordHash = PasswordHasher.hashPassword(password);
        User newUser = new User();
        newUser.setFullName(fullName.trim());
        newUser.setEmail(cleanEmail);
        newUser.setPhone(normalizedPhone);
        newUser.setPhoneVerified(false);
        newUser.setSmsAlertsEnabled(true);
        newUser.setSmsDepositAlerts(true);
        newUser.setSmsWithdrawalAlerts(true);
        newUser.setSmsTransferAlerts(true);
        newUser.setSmsTransferOtpRequired(false);
        newUser.setPasswordHash(passwordHash);
        newUser.setEmailVerified(true);
        newUser.setCreatedAt(LocalDateTime.now());
        newUser.setUpdatedAt(LocalDateTime.now());

        String accNum = accountRepository.generateUniqueAccountNumber();
        BankAccount account = new BankAccount();
        account.setAccountNumber(accNum);
        account.setHolderName(fullName.trim());
        account.setPinHash(PasswordHasher.hashPin("1234"));
        account.setBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN));
        account.setAccountStatus(AccountStatus.ACTIVE);
        account.setFailedAttempts(0);
        account.setCreatedAt(LocalDateTime.now());

        try (java.sql.Connection conn = com.atm.database.DatabaseConnection.getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                User savedUser = userRepository.save(newUser, conn);
                account.setUserId(savedUser.getUserId());
                BankAccount savedAccount = accountRepository.save(account, conn);
                conn.commit();

                // If user registered with mobile, send welcome SMS
                if (normalizedPhone != null) {
                    try {
                        com.atm.service.SmsService.getInstance().sendWelcomeAlert(
                                savedUser.getUserId(), normalizedPhone, savedUser.getFullName(), savedAccount.getAccountNumber()
                        );
                    } catch (Exception ignored) {}
                }

                return savedAccount;
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(originalAutoCommit);
            }
        }
    }

    /**
     * Legacy / backward-compatible method for initiateSignup.
     * Completes registration directly and returns the User.
     */
    public synchronized User initiateSignup(String fullName, String email, String password, String confirmPassword) throws Exception {
        BankAccount acc = registerUser(fullName, email, password, confirmPassword);
        return userRepository.findByEmail(email.trim().toLowerCase()).orElseThrow();
    }

    /**
     * Legacy / backward-compatible method for completeVerification.
     */
    public synchronized BankAccount completeVerification(String email, String rawOtp, String rawPin) throws Exception {
        if (email == null || email.trim().isEmpty()) {
            throw new AtmException("Email is required.");
        }
        String cleanEmail = email.trim().toLowerCase();
        Optional<User> userOpt = userRepository.findByEmail(cleanEmail);
        if (userOpt.isEmpty()) {
            throw new AtmException("Registration session not found. Please sign up again.");
        }
        User user = userOpt.get();
        userRepository.markEmailVerified(user.getUserId());

        Optional<BankAccount> existingAcc = accountRepository.findByUserId(user.getUserId());
        if (existingAcc.isPresent()) {
            if (rawPin != null && rawPin.trim().matches("^\\d{4}$")) {
                accountRepository.updatePin(existingAcc.get().getAccountId(), PasswordHasher.hashPin(rawPin.trim()));
            }
            return existingAcc.get();
        }

        String pin = (rawPin != null && rawPin.trim().matches("^\\d{4}$")) ? rawPin.trim() : "1234";
        String accNum = accountRepository.generateUniqueAccountNumber();
        BankAccount account = new BankAccount();
        account.setUserId(user.getUserId());
        account.setAccountNumber(accNum);
        account.setHolderName(user.getFullName());
        account.setPinHash(PasswordHasher.hashPin(pin));
        account.setBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN));
        account.setAccountStatus(AccountStatus.ACTIVE);
        account.setFailedAttempts(0);
        account.setCreatedAt(LocalDateTime.now());

        return accountRepository.save(account);
    }
}
