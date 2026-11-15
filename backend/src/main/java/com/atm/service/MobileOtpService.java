package com.atm.service;

import com.atm.exception.AtmException;
import com.atm.model.MobileOtp;
import com.atm.repository.MobileOtpRepository;
import com.atm.util.PasswordHasher;
import com.atm.util.PhoneValidator;

import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Service orchestrating Mobile SMS One-Time Password (OTP) verification.
 * Enforces rate limiting, resend cooldowns, attempt limits, salted cryptographic hashing,
 * and 5-minute expiry windows.
 */
public class MobileOtpService {

    public static class MobileOtpExpiredException extends AtmException {
        public MobileOtpExpiredException(String message) {
            super(message, 400);
        }
    }

    public static class InvalidMobileOtpException extends AtmException {
        private final int remainingAttempts;

        public InvalidMobileOtpException(String message, int remainingAttempts) {
            super(message, 400);
            this.remainingAttempts = remainingAttempts;
        }

        public int getRemainingAttempts() {
            return remainingAttempts;
        }
    }

    public static class MaxMobileOtpAttemptsException extends AtmException {
        public MaxMobileOtpAttemptsException(String message) {
            super(message, 429);
        }
    }

    public static class MobileOtpRateLimitException extends AtmException {
        private final long retryAfterSeconds;

        public MobileOtpRateLimitException(String message, long retryAfterSeconds) {
            super(message, 429);
            this.retryAfterSeconds = retryAfterSeconds;
        }

        public long getRetryAfterSeconds() {
            return retryAfterSeconds;
        }
    }

    private final MobileOtpRepository otpRepository;
    private final SmsService smsService;

    public MobileOtpService() {
        this(new MobileOtpRepository(), new SmsService());
    }

    public MobileOtpService(MobileOtpRepository otpRepository, SmsService smsService) {
        this.otpRepository = otpRepository;
        this.smsService = smsService;
    }

    /**
     * Generates a secure random 6-digit OTP, stores its salted cryptographic hash,
     * and delivers it via SMS.
     *
     * @param userId      User ID (if authenticated)
     * @param rawPhone    Destination Indian mobile number
     * @param purpose     Purpose code (e.g. PHONE_VERIFY, TRANSFER_AUTH)
     * @param referenceId Optional reference ID (e.g. idempotency key or account)
     * @return MobileOtp record metadata
     */
    public synchronized MobileOtp generateAndSendOtp(Long userId, String rawPhone, String purpose, String referenceId) throws Exception {
        if (!PhoneValidator.isValidIndianMobile(rawPhone)) {
            throw new IllegalArgumentException("A valid 10-digit Indian mobile number is required.");
        }

        String normalizedPhone = PhoneValidator.normalizeIndianMobile(rawPhone);

        // 1. Hourly rate limit check (Max 5 OTP requests per hour per phone)
        int hourlyCount = otpRepository.countRecentOtpsInHour(normalizedPhone);
        if (hourlyCount >= MobileOtp.MAX_HOURLY_RESENDS) {
            throw new MobileOtpRateLimitException("Too many verification attempts for this phone number. Please try again in one hour.", 3600);
        }

        // 2. Cooldown check between resends (60 seconds)
        Optional<MobileOtp> existingOpt = otpRepository.findLatestActiveWithRef(normalizedPhone, purpose, referenceId);
        int resendCount = 0;
        if (existingOpt.isPresent()) {
            MobileOtp existing = existingOpt.get();
            resendCount = existing.getResendCount() + 1;
            if (existing.getLastSentAt() != null) {
                long secondsSinceLast = Duration.between(existing.getLastSentAt(), LocalDateTime.now()).getSeconds();
                if (secondsSinceLast < MobileOtp.RESEND_COOLDOWN_SECONDS) {
                    long waitSeconds = MobileOtp.RESEND_COOLDOWN_SECONDS - secondsSinceLast;
                    throw new MobileOtpRateLimitException("Please wait " + waitSeconds + " second(s) before requesting another SMS code.", waitSeconds);
                }
            }
            // Invalidate the previous active OTP
            otpRepository.invalidatePrevious(normalizedPhone, purpose);
        }

        // 3. Generate secure random 6-digit OTP
        String rawOtp = PasswordHasher.generateOtp();
        String otpHash = PasswordHasher.hashOtp(rawOtp);

        // 4. Persist record (only salted hash is stored!)
        MobileOtp record = new MobileOtp();
        record.setUserId(userId);
        record.setPhoneNumber(normalizedPhone);
        record.setOtpHash(otpHash);
        record.setPurpose(purpose);
        record.setReferenceId(referenceId);
        record.setExpiresAt(LocalDateTime.now().plusMinutes(MobileOtp.EXPIRY_MINUTES));
        record.setAttempts(0);
        record.setMaxAttempts(MobileOtp.DEFAULT_MAX_ATTEMPTS);
        record.setResendCount(resendCount);
        record.setLastSentAt(LocalDateTime.now());
        record.setCreatedAt(LocalDateTime.now());

        otpRepository.save(record);

        // 5. Deliver via SMS Service
        smsService.sendOtpSms(userId, normalizedPhone, rawOtp, purpose, referenceId);

        return record;
    }

    public synchronized boolean verifyOtp(Long userId, String rawPhone, String purpose, String enteredOtp) throws Exception {
        return verifyOtp(userId, rawPhone, purpose, enteredOtp, null);
    }

    /**
     * Verifies an entered SMS OTP.
     * Enforces expiry (5 minutes) and attempt limits (max 3).
     *
     * @param userId      User ID (if authenticated)
     * @param rawPhone    Phone number
     * @param purpose     Purpose code
     * @param enteredOtp  6-digit code entered by user
     * @param referenceId Optional reference ID
     * @return true if OTP is valid and verified
     */
    public synchronized boolean verifyOtp(Long userId, String rawPhone, String purpose, String enteredOtp, String referenceId) throws Exception {
        if (enteredOtp == null || !enteredOtp.trim().matches("^\\d{6}$")) {
            throw new InvalidMobileOtpException("Verification code must be exactly 6 digits.", 0);
        }

        String normalizedPhone = PhoneValidator.normalizeIndianMobile(rawPhone);

        Optional<MobileOtp> otpOpt = otpRepository.findLatestActiveWithRef(normalizedPhone, purpose, referenceId);
        if (otpOpt.isEmpty()) {
            throw new MobileOtpExpiredException("No active verification code found for this phone number. Please request a new code.");
        }

        MobileOtp record = otpOpt.get();

        // Check if already verified
        if (record.isVerified()) {
            return true;
        }

        // Check if expired
        if (record.isExpired()) {
            throw new MobileOtpExpiredException("This verification code has expired (valid for 5 minutes). Please request a fresh code.");
        }

        // Check attempt count
        if (record.hasExceededAttempts()) {
            throw new MaxMobileOtpAttemptsException("Maximum verification attempts exceeded. For security, this code is now invalid. Please request a new code.");
        }

        // Verify cryptographic hash
        boolean matches = PasswordHasher.verifyOtp(enteredOtp.trim(), record.getOtpHash());
        if (!matches) {
            otpRepository.incrementAttempts(record.getOtpId());
            int remaining = record.getRemainingAttempts() - 1;
            if (remaining <= 0) {
                throw new MaxMobileOtpAttemptsException("Incorrect code. Maximum attempts reached. This code is now invalid.");
            }
            throw new InvalidMobileOtpException("Incorrect SMS verification code. " + remaining + " attempt(s) remaining.", remaining);
        }

        // Code is correct: mark verified in DB
        otpRepository.markVerified(record.getOtpId());
        return true;
    }
}
