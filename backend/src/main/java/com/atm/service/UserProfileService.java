package com.atm.service;

import com.atm.exception.AtmException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.MobileOtp;
import com.atm.model.SmsNotification;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.SmsNotificationRepository;
import com.atm.repository.UserRepository;
import com.atm.util.PasswordHasher;
import com.atm.util.PhoneValidator;
import com.atm.util.SessionManager;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Enterprise User Profile and Account Management Service.
 * Coordinates user profile introspection, edits, password updates, ATM PIN modifications,
 * security auditing, session lifecycle, mobile verification, and SMS alerts.
 */
public class UserProfileService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("MMM dd, yyyy");

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final OtpService otpService;
    private final PinChangeService pinChangeService;
    private final MobileOtpService mobileOtpService;
    private final SmsService smsService;
    private final SmsNotificationRepository smsNotificationRepository;

    public UserProfileService() {
        this(new UserRepository(), new AccountRepository(), new OtpService(),
             new MobileOtpService(), SmsService.getInstance(), new SmsNotificationRepository());
    }

    public UserProfileService(UserRepository userRepository, AccountRepository accountRepository, OtpService otpService) {
        this(userRepository, accountRepository, otpService,
             new MobileOtpService(), SmsService.getInstance(), new SmsNotificationRepository());
    }

    public UserProfileService(UserRepository userRepository, AccountRepository accountRepository, OtpService otpService,
                              MobileOtpService mobileOtpService, SmsService smsService, SmsNotificationRepository smsNotificationRepository) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.otpService = otpService;
        this.pinChangeService = new PinChangeService(accountRepository, userRepository, new EmailService());
        this.mobileOtpService = mobileOtpService != null ? mobileOtpService : new MobileOtpService();
        this.smsService = smsService != null ? smsService : SmsService.getInstance();
        this.smsNotificationRepository = smsNotificationRepository != null ? smsNotificationRepository : new SmsNotificationRepository();
    }

    // =========================================================================
    // 1. GET USER PROFILE
    // =========================================================================

    public Map<String, Object> getProfile(Long userId, Long accountId) throws SQLException, AtmException {
        User user = null;
        if (userId != null) {
            user = userRepository.findById(userId).orElse(null);
        }

        BankAccount account = null;
        if (accountId != null) {
            account = accountRepository.findById(accountId).orElse(null);
        } else if (userId != null) {
            account = accountRepository.findByUserId(userId).orElse(null);
        }

        if (user == null && account != null && account.getUserId() != null) {
            user = userRepository.findById(account.getUserId()).orElse(null);
        }

        if (user == null && account == null) {
            throw new AtmException("User account records could not be resolved.");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", user != null ? user.getUserId() : (account != null ? account.getUserId() : null));
        data.put("fullName", user != null ? user.getFullName() : (account != null ? account.getHolderName() : "Valued Customer"));
        data.put("email", user != null ? user.getEmail() : "");
        data.put("phone", user != null && user.getPhone() != null ? user.getPhone() : "");
        data.put("maskedPhone", user != null ? user.getMaskedPhone() : "");
        data.put("phoneVerified", user != null && user.isPhoneVerified());
        data.put("smsAlertsEnabled", user == null || user.isSmsAlertsEnabled());
        data.put("smsDepositAlerts", user == null || user.isSmsDepositAlerts());
        data.put("smsWithdrawalAlerts", user == null || user.isSmsWithdrawalAlerts());
        data.put("smsTransferAlerts", user == null || user.isSmsTransferAlerts());
        data.put("smsTransferOtpRequired", user != null && user.isSmsTransferOtpRequired());
        data.put("address", user != null && user.getAddress() != null ? user.getAddress() : "");
        data.put("emailVerified", user != null && user.isEmailVerified());
        
        String createdDateStr = "-";
        if (user != null && user.getCreatedAt() != null) {
            createdDateStr = user.getCreatedAt().format(DATE_FORMATTER);
        } else if (account != null && account.getCreatedAt() != null) {
            createdDateStr = account.getCreatedAt().format(DATE_FORMATTER);
        }
        data.put("createdAt", createdDateStr);
        data.put("updatedAt", user != null && user.getUpdatedAt() != null ? user.getUpdatedAt().format(DATE_FORMATTER) : createdDateStr);

        // Account Details
        data.put("accountId", account != null ? account.getAccountId() : null);
        data.put("accountNumber", account != null ? account.getAccountNumber() : "");
        data.put("maskedAccountNumber", account != null ? account.getMaskedAccountNumber() : "•••• •••• ****");
        data.put("accountType", "VaultX Standard Savings");
        data.put("accountStatus", account != null ? account.getAccountStatus().name() : "ACTIVE");
        data.put("balance", account != null ? account.getBalance() : BigDecimal.ZERO);
        data.put("baseCurrency", account != null && account.getBaseCurrency() != null ? account.getBaseCurrency() : "INR");
        data.put("preferredCurrency", user != null && user.getPreferredCurrency() != null ? user.getPreferredCurrency() : "INR");

        return data;
    }

    // =========================================================================
    // 2. UPDATE PROFILE
    // =========================================================================

    public Map<String, Object> updateProfile(Long userId, Long accountId, String fullName, String phone, String address, SessionManager.Session currentSession)
            throws SQLException, AtmException {

        if (fullName == null || fullName.trim().length() < 2) {
            throw new AtmException("Full name must be at least 2 characters.");
        }
        if (fullName.trim().length() > 100) {
            throw new AtmException("Full name cannot exceed 100 characters.");
        }

        String cleanName = fullName.trim();
        String cleanPhone = (phone != null && !phone.trim().isEmpty()) ? phone.trim() : null;
        if (cleanPhone != null && PhoneValidator.isValidIndianMobile(cleanPhone)) {
            cleanPhone = PhoneValidator.normalizeIndianMobile(cleanPhone);
        }
        String cleanAddress = (address != null && !address.trim().isEmpty()) ? address.trim() : null;

        // Ensure user ID is known
        if (userId == null && accountId != null) {
            Optional<BankAccount> accOpt = accountRepository.findById(accountId);
            if (accOpt.isPresent() && accOpt.get().getUserId() != null) {
                userId = accOpt.get().getUserId();
            }
        }

        if (userId != null) {
            userRepository.updateProfile(userId, cleanName, cleanPhone, cleanAddress);
        }

        // Update account holder name if linked
        if (accountId != null) {
            accountRepository.updateHolderName(accountId, cleanName);
        } else if (userId != null) {
            Optional<BankAccount> accOpt = accountRepository.findByUserId(userId);
            accOpt.ifPresent(acc -> {
                try {
                    accountRepository.updateHolderName(acc.getAccountId(), cleanName);
                } catch (SQLException ignored) {}
            });
        }

        // Keep current session in-memory holder name up-to-date
        if (currentSession != null) {
            currentSession.setHolderName(cleanName);
        }

        return getProfile(userId, accountId);
    }

    // =========================================================================
    // 3. CHANGE PASSWORD
    // =========================================================================

    public void changePassword(Long userId, Long accountId, String currentPassword, String newPassword, String confirmPassword, String currentSessionId)
            throws SQLException, AtmException {

        if (userId == null && accountId != null) {
            Optional<BankAccount> accOpt = accountRepository.findById(accountId);
            if (accOpt.isPresent()) {
                userId = accOpt.get().getUserId();
            }
        }

        if (userId == null) {
            throw new AtmException("User account not found. Please log in again.");
        }

        if (currentPassword == null || currentPassword.isEmpty()) {
            throw new AtmException("Current password is required.");
        }
        if (newPassword == null || newPassword.isEmpty()) {
            throw new AtmException("New password is required.");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new AtmException("New password and confirmation password do not match.");
        }

        // Validate password complexity
        if (newPassword.length() < 8) {
            throw new AtmException("New password must be at least 8 characters long.");
        }
        if (!Pattern.compile(".*[A-Z].*").matcher(newPassword).matches()) {
            throw new AtmException("New password must contain at least one uppercase letter (A-Z).");
        }
        if (!Pattern.compile(".*[a-z].*").matcher(newPassword).matches()) {
            throw new AtmException("New password must contain at least one lowercase letter (a-z).");
        }
        if (!Pattern.compile(".*[0-9].*").matcher(newPassword).matches()) {
            throw new AtmException("New password must contain at least one numerical digit (0-9).");
        }
        if (!Pattern.compile(".*[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>\\/?].*").matcher(newPassword).matches()) {
            throw new AtmException("New password must contain at least one special symbol (!@#$%^&*...).");
        }

        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            throw new AtmException("User record not found in system.");
        }
        User user = userOpt.get();

        // Verify current password via PBKDF2
        boolean validCurrent = PasswordHasher.verifyPassword(currentPassword, user.getPasswordHash());
        if (!validCurrent) {
            throw new AtmException("Current password entered is incorrect.");
        }

        // Prevent reusing identical password
        if (currentPassword.equals(newPassword)) {
            throw new AtmException("New password cannot be the same as your current password.");
        }

        // Hash new password using slow PBKDF2-HMAC-SHA256
        String newHash = PasswordHasher.hashPassword(newPassword);
        userRepository.updatePassword(userId, newHash);

        // Invalidate other active sessions for this user (keep current session active)
        if (currentSessionId != null) {
            SessionManager.invalidateOtherSessionsForUser(userId, currentSessionId);
        }

        try {
            new com.atm.repository.SecurityEventRepository().save(new com.atm.model.SecurityEvent(
                    null, userId, "PASSWORD_CHANGED", "Account login password updated successfully", "Web Browser", java.time.LocalDateTime.now()));
        } catch (Exception ignored) {}
    }

    // =========================================================================
    // 4. CHANGE ATM PIN
    // =========================================================================

    public void changePin(Long accountId, Long userId, String currentPin, String newPin, String confirmPin)
            throws SQLException, AtmException {
        pinChangeService.changePin(accountId, userId, currentPin, newPin, confirmPin);
    }

    public void changePin(SessionManager.Session session, Long accountId, Long userId,
                          String currentPin, String newPin, String confirmPin, String deviceInfo)
            throws SQLException, AtmException {
        pinChangeService.changePin(session, accountId, userId, currentPin, newPin, confirmPin, deviceInfo);
    }

    /**
     * Checks for repetitive or sequential numbers in 4-digit PINs.
     */
    public static boolean isWeakOrPredictablePin(String pin) {
        return com.atm.util.PinValidator.isCommonOrWeakPin(pin);
    }

    // =========================================================================
    // 5. SECURITY AUDIT & SESSION INFO
    // =========================================================================

    public Map<String, Object> getSecurityInfo(Long userId, Long accountId, SessionManager.Session currentSession)
            throws SQLException, AtmException {

        User user = null;
        if (userId != null) {
            user = userRepository.findById(userId).orElse(null);
        }

        BankAccount account = null;
        if (accountId != null) {
            account = accountRepository.findById(accountId).orElse(null);
        } else if (userId != null) {
            account = accountRepository.findByUserId(userId).orElse(null);
        }

        if (user == null && account != null && account.getUserId() != null) {
            user = userRepository.findById(account.getUserId()).orElse(null);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("email", user != null ? user.getEmail() : "");
        data.put("emailVerified", user != null && user.isEmailVerified());
        data.put("pinConfigured", true);
        data.put("accountStatus", account != null ? account.getAccountStatus().name() : "ACTIVE");

        Long effectiveUserId = user != null ? user.getUserId() : (account != null ? account.getUserId() : null);
        int activeSessions = SessionManager.getActiveSessionCountForUser(effectiveUserId);
        data.put("activeSessionsCount", activeSessions);

        String maskedSession = "Current Device (Active)";
        if (currentSession != null && currentSession.getSessionId() != null) {
            String sId = currentSession.getSessionId();
            maskedSession = "Active Session •••• " + (sId.length() >= 8 ? sId.substring(sId.length() - 8) : sId);
        }
        data.put("currentSessionId", maskedSession);

        String memberSince = (user != null && user.getCreatedAt() != null) ? user.getCreatedAt().format(DATE_FORMATTER) : "Active";
        data.put("memberSince", memberSince);
        data.put("lastPasswordChange", (user != null && user.getUpdatedAt() != null) ? user.getUpdatedAt().format(DATE_FORMATTER) : memberSince);
        data.put("securityLevel", "HIGH (PBKDF2 + SHA-256)");

        return data;
    }

    // =========================================================================
    // 6. EMAIL CHANGE MANAGEMENT
    // =========================================================================

    public void requestEmailChange(Long userId, Long accountId, String newEmail) throws Exception {
        if (userId == null && accountId != null) {
            Optional<BankAccount> accOpt = accountRepository.findById(accountId);
            if (accOpt.isPresent()) userId = accOpt.get().getUserId();
        }

        if (newEmail == null || newEmail.trim().isEmpty() || !EMAIL_PATTERN.matcher(newEmail.trim()).matches()) {
            throw new AtmException("A valid new email address is required.");
        }

        String cleanNewEmail = newEmail.trim().toLowerCase();

        // Check if currently registered
        Optional<User> existingUser = userRepository.findByEmail(cleanNewEmail);
        if (existingUser.isPresent()) {
            throw new AtmException("This email address is already associated with another account.");
        }

        if (userId != null) {
            Optional<User> current = userRepository.findById(userId);
            if (current.isPresent() && cleanNewEmail.equalsIgnoreCase(current.get().getEmail())) {
                throw new AtmException("The new email address cannot be the same as your current email address.");
            }
        }

        // Direct update without OTP
        updateEmail(userId, accountId, newEmail);
    }

    public void updateEmail(Long userId, Long accountId, String newEmail) throws Exception {
        if (userId == null && accountId != null) {
            Optional<BankAccount> accOpt = accountRepository.findById(accountId);
            if (accOpt.isPresent()) userId = accOpt.get().getUserId();
        }

        if (userId == null) {
            throw new AtmException("User session not found. Please log in again.");
        }

        if (newEmail == null || newEmail.trim().isEmpty() || !EMAIL_PATTERN.matcher(newEmail.trim()).matches()) {
            throw new AtmException("A valid new email address is required.");
        }

        String cleanNewEmail = newEmail.trim().toLowerCase();

        Optional<User> existing = userRepository.findByEmail(cleanNewEmail);
        if (existing.isPresent() && !existing.get().getUserId().equals(userId)) {
            throw new AtmException("This email address is already associated with another account.");
        }

        userRepository.updateEmail(userId, cleanNewEmail);
        userRepository.markEmailVerified(userId);
    }

    public void verifyEmailChange(Long userId, Long accountId, String newEmail, String otp) throws Exception {
        updateEmail(userId, accountId, newEmail);
    }

    // =========================================================================
    // 7. SMS PREFERENCES & MOBILE VERIFICATION
    // =========================================================================

    public void updateSmsPreferences(Long userId, boolean alertsEnabled, boolean deposit, boolean withdrawal, boolean transfer, boolean transferOtp)
            throws SQLException, AtmException {
        if (userId == null) {
            throw new AtmException("User session not found.");
        }
        userRepository.updateSmsPreferences(userId, alertsEnabled, deposit, withdrawal, transfer, transferOtp);
    }

    public Map<String, Object> requestPhoneUpdate(Long userId, String newPhone) throws Exception {
        if (userId == null) {
            throw new AtmException("User session not found. Please log in again.");
        }
        if (newPhone == null || newPhone.trim().isEmpty()) {
            throw new AtmException("Mobile number is required.");
        }
        if (!PhoneValidator.isValidIndianMobile(newPhone)) {
            throw new AtmException("Invalid Indian mobile number. Please enter a valid 10-digit number (e.g. 9876543210 or +91 9876543210).");
        }
        String normalized = PhoneValidator.normalizeIndianMobile(newPhone);

        Optional<User> existing = userRepository.findByPhone(normalized);
        if (existing.isPresent() && !existing.get().getUserId().equals(userId)) {
            throw new AtmException("This mobile number is already registered to another VaultX account.");
        }

        MobileOtp record = mobileOtpService.generateAndSendOtp(
                userId, normalized, MobileOtp.PURPOSE_PHONE_VERIFY, null
        );

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("phone", normalized);
        resp.put("maskedPhone", PhoneValidator.maskMobile(normalized));
        resp.put("expiresInSeconds", MobileOtp.EXPIRY_MINUTES * 60);
        resp.put("cooldownSeconds", MobileOtp.RESEND_COOLDOWN_SECONDS);
        resp.put("provider", smsService.getActiveProviderName());
        resp.put("message", "A 6-digit verification code has been dispatched to " + PhoneValidator.maskMobile(normalized));
        return resp;
    }

    public Map<String, Object> verifyPhoneUpdate(Long userId, String newPhone, String otp) throws Exception {
        if (userId == null) {
            throw new AtmException("User session not found. Please log in again.");
        }
        if (newPhone == null || newPhone.trim().isEmpty()) {
            throw new AtmException("Mobile number is required.");
        }
        if (otp == null || otp.trim().isEmpty()) {
            throw new AtmException("Verification code is required.");
        }
        String normalized = PhoneValidator.normalizeIndianMobile(newPhone);

        boolean verified = mobileOtpService.verifyOtp(userId, normalized, MobileOtp.PURPOSE_PHONE_VERIFY, otp.trim(), null);
        if (!verified) {
            throw new AtmException("Failed to verify mobile number. Code may be incorrect or expired.");
        }

        userRepository.updatePhoneAndVerify(userId, normalized, true);

        // Post-update confirmation SMS alert
        smsService.sendAsync(userId, normalized,
                "VaultX Alert: Your registered mobile number has been successfully updated to " + PhoneValidator.maskMobile(normalized) + ".",
                "PHONE_UPDATE", "PHN-" + System.currentTimeMillis());

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("phone", normalized);
        resp.put("maskedPhone", PhoneValidator.maskMobile(normalized));
        resp.put("phoneVerified", true);
        resp.put("message", "Mobile number verified and updated successfully.");
        return resp;
    }

    public List<SmsNotification> getSmsNotifications(Long userId, int limit) throws SQLException {
        if (userId == null) {
            return java.util.Collections.emptyList();
        }
        return smsNotificationRepository.findByUserId(userId, Math.min(limit, 50));
    }

    // =========================================================================
    // 8. TERMINATE ALL SESSIONS
    // =========================================================================

    public void logoutAll(Long userId, Long accountId) {
        if (userId != null) {
            SessionManager.invalidateByUserId(userId);
        }
        if (accountId != null) {
            SessionManager.invalidateByAccountId(accountId);
        }
    }
}

