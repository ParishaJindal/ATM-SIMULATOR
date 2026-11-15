package com.atm.service;

import com.atm.exception.AtmException;
import com.atm.model.OtpVerification;
import com.atm.repository.OtpRepository;
import com.atm.util.PasswordHasher;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Service orchestrating Email One-Time Password lifecycle.
 * Manages generation, salted hashing, rate limiting, expiry, and attempt restrictions.
 */
public class OtpService {

    public static class OtpExpiredException extends AtmException {
        public OtpExpiredException(String message) {
            super(message);
        }
    }

    public static class InvalidOtpException extends AtmException {
        private final int remainingAttempts;
        public InvalidOtpException(String message, int remainingAttempts) {
            super(message);
            this.remainingAttempts = remainingAttempts;
        }
        public int getRemainingAttempts() {
            return remainingAttempts;
        }
    }

    public static class MaxAttemptsExceededException extends AtmException {
        public MaxAttemptsExceededException(String message) {
            super(message);
        }
    }

    public static class RateLimitException extends AtmException {
        private final long retryAfterSeconds;
        public RateLimitException(String message, long retryAfterSeconds) {
            super(message);
            this.retryAfterSeconds = retryAfterSeconds;
        }
        public long getRetryAfterSeconds() {
            return retryAfterSeconds;
        }
    }

    private final OtpRepository otpRepository;
    private final EmailService emailService;

    public OtpService() {
        this.otpRepository = new OtpRepository();
        this.emailService = new EmailService();
    }

    public OtpService(OtpRepository otpRepository, EmailService emailService) {
        this.otpRepository = otpRepository;
        this.emailService = emailService;
    }

    /**
     * Generates a new 6-digit OTP, stores its salted cryptographic hash, and delivers it via email.
     * Enforces resend cooldown. Invalidates previous unused OTPs for the same purpose.
     */
    public synchronized OtpVerification generateAndSendOtp(String email, Long userId, String purpose) throws Exception {
        if (email == null || email.trim().isEmpty()) {
            throw new IllegalArgumentException("Email address is required.");
        }
        String cleanEmail = email.trim().toLowerCase();

        // 1. Check rate limiting (cooldown between resends)
        Optional<OtpVerification> existingOpt = otpRepository.findLatestActive(cleanEmail, purpose);
        int resendCount = 0;
        if (existingOpt.isPresent()) {
            OtpVerification existing = existingOpt.get();
            resendCount = existing.getResendCount() + 1;
            if (existing.getLastSentAt() != null) {
                long secondsSinceLast = java.time.Duration.between(existing.getLastSentAt(), LocalDateTime.now()).getSeconds();
                if (secondsSinceLast < OtpVerification.RESEND_COOLDOWN_SECONDS) {
                    long waitSeconds = OtpVerification.RESEND_COOLDOWN_SECONDS - secondsSinceLast;
                    throw new RateLimitException("Please wait " + waitSeconds + " second(s) before requesting a new code.", waitSeconds);
                }
            }
            // Invalidate the previous active OTP
            otpRepository.invalidatePrevious(cleanEmail, purpose);
        }

        // 2. Generate random 6-digit code
        String rawOtp = PasswordHasher.generateOtp();
        String otpHash = PasswordHasher.hashOtp(rawOtp);

        // 3. Persist hashed OTP
        OtpVerification record = new OtpVerification();
        record.setUserId(userId);
        record.setEmail(cleanEmail);
        record.setOtpHash(otpHash);
        record.setPurpose(purpose);
        record.setExpiresAt(LocalDateTime.now().plusMinutes(OtpVerification.EXPIRY_MINUTES));
        record.setAttempts(0);
        record.setResendCount(resendCount);
        record.setLastSentAt(LocalDateTime.now());
        record.setCreatedAt(LocalDateTime.now());

        OtpVerification saved = otpRepository.save(record);

        // 4. Send email (throws on real failure so caller knows delivery failed)
        emailService.sendOtpEmail(cleanEmail, rawOtp, purpose);

        return saved;
    }

    /**
     * Verifies the submitted OTP against the latest active verification record.
     * Enforces attempt limits and expiry. Marks as used upon success.
     */
    public synchronized boolean verifyOtp(String email, String rawOtp, String purpose)
            throws SQLException, OtpExpiredException, InvalidOtpException, MaxAttemptsExceededException {

        if (email == null || rawOtp == null) {
            throw new InvalidOtpException("Email and OTP are both required.", 0);
        }
        String cleanEmail = email.trim().toLowerCase();
        String cleanOtp = rawOtp.trim();

        Optional<OtpVerification> otpOpt = otpRepository.findLatestActive(cleanEmail, purpose);
        if (otpOpt.isEmpty()) {
            throw new OtpExpiredException("No active verification code found. Please request a new code.");
        }

        OtpVerification record = otpOpt.get();

        // Check if already used
        if (record.isUsed()) {
            throw new OtpExpiredException("This verification code has already been used. Please request a new one.");
        }

        // Check if expired
        if (record.isExpired()) {
            otpRepository.markUsed(record.getVerificationId()); // Invalidate expired code
            throw new OtpExpiredException("Verification code has expired. Codes are valid for 5 minutes.");
        }

        // Check if maximum attempts exceeded
        if (record.hasExceededAttempts()) {
            otpRepository.markUsed(record.getVerificationId()); // Lock out this OTP
            throw new MaxAttemptsExceededException("Maximum incorrect attempts (5) reached. Please request a new code.");
        }

        // Constant-time hash verification
        boolean isValid = PasswordHasher.verifyOtp(cleanOtp, record.getOtpHash());

        if (!isValid) {
            otpRepository.incrementAttempts(record.getVerificationId());
            int remaining = record.getRemainingAttempts() - 1;
            if (remaining <= 0) {
                otpRepository.markUsed(record.getVerificationId());
                throw new MaxAttemptsExceededException("Maximum incorrect attempts reached. Please request a new verification code.");
            } else {
                throw new InvalidOtpException("Invalid verification code. " + remaining + " attempt(s) remaining.", remaining);
            }
        }

        // Success: Invalidate OTP so it cannot be replayed
        otpRepository.markUsed(record.getVerificationId());
        return true;
    }
}

