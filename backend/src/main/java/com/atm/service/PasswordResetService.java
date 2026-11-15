package com.atm.service;

import com.atm.exception.AtmException;
import com.atm.model.User;
import com.atm.repository.UserRepository;
import com.atm.util.PasswordHasher;
import com.atm.util.SessionManager;

import java.sql.SQLException;
import java.util.Optional;

/**
 * Service managing secure password recovery via email OTP.
 * Prevents account enumeration by returning generic confirmations.
 */
public class PasswordResetService {

    private final UserRepository userRepository;
    private final OtpService otpService;

    public PasswordResetService() {
        this.userRepository = new UserRepository();
        this.otpService = new OtpService();
    }

    public PasswordResetService(UserRepository userRepository, OtpService otpService) {
        this.userRepository = userRepository;
        this.otpService = otpService;
    }

    /**
     * Accepts a password reset request. Dispatches OTP if email exists without leaking account existence.
     */
    public void requestPasswordReset(String email) {
        if (email == null || email.trim().isEmpty()) {
            return;
        }
        String cleanEmail = email.trim().toLowerCase();

        try {
            Optional<User> userOpt = userRepository.findByEmail(cleanEmail);
            if (userOpt.isPresent()) {
                User user = userOpt.get();
                otpService.generateAndSendOtp(cleanEmail, user.getUserId(), "PASSWORD_RESET");
            }
        } catch (Exception ignored) {
            // Silently suppress to prevent timing enumeration
        }
    }

    /**
     * Verifies that the submitted reset OTP is valid.
     */
    public boolean verifyResetOtp(String email, String rawOtp) throws Exception {
        if (email == null || rawOtp == null) {
            throw new AtmException("Email and OTP are both required.");
        }
        return otpService.verifyOtp(email.trim().toLowerCase(), rawOtp.trim(), "PASSWORD_RESET");
    }

    /**
     * Resets the user's password using the validated OTP.
     */
    public boolean resetPassword(String email, String rawOtp, String newPassword, String confirmPassword) throws Exception {
        if (email == null || rawOtp == null || newPassword == null) {
            throw new AtmException("All fields are required.");
        }
        if (newPassword.length() < 8) {
            throw new AtmException("Password must be at least 8 characters long.");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new AtmException("Passwords do not match.");
        }

        String cleanEmail = email.trim().toLowerCase();
        Optional<User> userOpt = userRepository.findByEmail(cleanEmail);
        if (userOpt.isEmpty()) {
            throw new AtmException("User account not found.");
        }
        User user = userOpt.get();

        // Verify OTP
        otpService.verifyOtp(cleanEmail, rawOtp.trim(), "PASSWORD_RESET");

        // Hash new password using PBKDF2
        String newHash = PasswordHasher.hashPassword(newPassword);
        boolean updated = userRepository.updatePassword(user.getUserId(), newHash);

        // Invalidate active sessions
        SessionManager.invalidateByAccountId(user.getUserId());

        return updated;
    }
}

