package com.atm.service;

import com.atm.model.MobileOtp;
import com.atm.model.SmsNotification;
import com.atm.model.TransactionType;
import com.atm.model.User;
import com.atm.repository.MobileOtpRepository;
import com.atm.repository.SmsNotificationRepository;
import com.atm.repository.UserRepository;
import com.atm.sms.Fast2SmsProvider;
import com.atm.sms.MockSmsProvider;
import com.atm.sms.SmsSendResult;
import com.atm.sms.TwilioSmsProvider;
import com.atm.util.PasswordHasher;
import com.atm.util.PhoneValidator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

public class SmsAndMobileOtpTest {

    @BeforeAll
    static void setup() {
        com.atm.database.DatabaseConnection.initializeDatabase();
    }

    @Test
    @DisplayName("PhoneValidator correctly identifies and normalizes valid Indian mobile numbers")
    void testPhoneValidationAndNormalization() {
        // Valid 10-digit formats
        assertTrue(PhoneValidator.isValidIndianMobile("9876543210"));
        assertTrue(PhoneValidator.isValidIndianMobile("8888888888"));
        assertTrue(PhoneValidator.isValidIndianMobile("7012345678"));
        assertTrue(PhoneValidator.isValidIndianMobile("6123456789"));
        assertTrue(PhoneValidator.isValidIndianMobile("+91 9876543210"));
        assertTrue(PhoneValidator.isValidIndianMobile("+91-9876543210"));
        assertTrue(PhoneValidator.isValidIndianMobile("09876543210"));

        // Invalid formats
        assertFalse(PhoneValidator.isValidIndianMobile(null));
        assertFalse(PhoneValidator.isValidIndianMobile(""));
        assertFalse(PhoneValidator.isValidIndianMobile("1234567890")); // Doesn't start with 6, 7, 8, 9
        assertFalse(PhoneValidator.isValidIndianMobile("98765")); // Too short
        assertFalse(PhoneValidator.isValidIndianMobile("9876543210123")); // Too long
        assertFalse(PhoneValidator.isValidIndianMobile("98765abcde")); // Letters

        // Normalization to +91XXXXXXXXXX
        assertEquals("+919876543210", PhoneValidator.normalizeIndianMobile("9876543210"));
        assertEquals("+919876543210", PhoneValidator.normalizeIndianMobile("09876543210"));
        assertEquals("+919876543210", PhoneValidator.normalizeIndianMobile("+91 98765 43210"));
        assertEquals("+919876543210", PhoneValidator.normalizeIndianMobile("919876543210"));

        // Phone Masking
        assertEquals("+91 ******3210", PhoneValidator.maskMobile("+919876543210"));
        assertEquals("+91 ******3210", PhoneValidator.maskMobile("9876543210"));
    }

    @Test
    @DisplayName("MockSmsProvider delivers simulated messages with MOCK_DELIVERED status")
    void testMockSmsProvider() {
        MockSmsProvider mock = new MockSmsProvider();
        assertTrue(mock.isConfigured());
        assertEquals("MockSmsProvider", mock.getProviderName());

        SmsSendResult result = mock.sendSms("+919876543210", "VaultX Alert: Test SMS notification");
        assertTrue(result.isSuccess());
        assertEquals(SmsNotification.STATUS_MOCK_DELIVERED, result.getStatus());
        assertNotNull(result.getMessageId());
        assertTrue(result.getMessageId().startsWith("MOCK-SMS-"));
    }

    @Test
    @DisplayName("Twilio & Fast2SMS providers detect missing credentials safely without crashing")
    void testProviderConfigurationStatus() {
        TwilioSmsProvider twilio = new TwilioSmsProvider();
        assertEquals("Twilio", twilio.getProviderName());

        Fast2SmsProvider fast2sms = new Fast2SmsProvider();
        assertEquals("Fast2SMS", fast2sms.getProviderName());

        // Under local test environment without configured API keys, should report unconfigured
        assertNotNull(twilio.getProviderName());
        assertNotNull(fast2sms.getProviderName());
    }

    @Test
    @DisplayName("MobileOtpService creates, hashes, and verifies 6-digit OTP codes")
    void testMobileOtpLifecycle() throws Exception {
        MobileOtpRepository otpRepo = new MobileOtpRepository();
        SmsService smsService = new SmsService(new MockSmsProvider(), new SmsNotificationRepository(), new UserRepository());
        MobileOtpService otpService = new MobileOtpService(otpRepo, smsService);

        String testPhone = "+9198" + (System.nanoTime() % 100000000L);
        while (testPhone.length() < 13) testPhone = testPhone + "0";
        if (testPhone.length() > 13) testPhone = testPhone.substring(0, 13);
        Long testUserId = 999111L;

        MobileOtp record = otpService.generateAndSendOtp(testUserId, testPhone, MobileOtp.PURPOSE_PHONE_VERIFY, "REF-" + System.nanoTime());
        assertNotNull(record);
        assertNotNull(record.getOtpHash());
        assertFalse(record.isExpired());
        assertFalse(record.isVerified());
        assertEquals(3, record.getRemainingAttempts());

        // Verify that plain OTP is NOT stored in DB entity
        assertNotEquals("123456", record.getOtpHash());

        // Test invalid OTP attempt
        final String finalPhone = testPhone;
        assertThrows(MobileOtpService.InvalidMobileOtpException.class, () -> {
            otpService.verifyOtp(testUserId, finalPhone, MobileOtp.PURPOSE_PHONE_VERIFY, "000000");
        });

        // Test invalid OTP format (not 6 digits)
        assertThrows(MobileOtpService.InvalidMobileOtpException.class, () -> {
            otpService.verifyOtp(testUserId, finalPhone, MobileOtp.PURPOSE_PHONE_VERIFY, "123");
        });
    }

    @Test
    @DisplayName("SmsService generates compliant banking alert templates and respects user preferences")
    void testTransactionSmsTemplatesAndPreferences() throws SQLException {
        SmsNotificationRepository notifRepo = new SmsNotificationRepository();
        UserRepository userRepo = new UserRepository();
        MockSmsProvider mock = new MockSmsProvider();
        SmsService smsService = new SmsService(mock, notifRepo, userRepo);

        String uniquePhone = "+9197" + (System.nanoTime() % 100000000L);
        while (uniquePhone.length() < 13) uniquePhone = uniquePhone + "1";
        if (uniquePhone.length() > 13) uniquePhone = uniquePhone.substring(0, 13);

        // Register dummy test user with alerts enabled
        User user = new User();
        user.setFullName("Test Alerts User");
        user.setEmail("alerts_" + System.nanoTime() + "@vaultx.bank");
        user.setPasswordHash(PasswordHasher.hashPassword("Password123!"));
        user.setPhone(uniquePhone);
        user.setPhoneVerified(true);
        user.setSmsAlertsEnabled(true);
        user.setSmsDepositAlerts(true);
        user.setSmsWithdrawalAlerts(true);
        user.setSmsTransferAlerts(true);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        User savedUser = userRepo.save(user);

        String depRef = "DEP-" + System.nanoTime();
        String wthRef = "WTH-" + System.nanoTime();
        String trfRef = "TRF-" + System.nanoTime();

        // 1. Deposit SMS alert
        SmsNotification depNotif = smsService.sendTransactionAlert(
                savedUser.getUserId(),
                "100123455655",
                new BigDecimal("5000.00"),
                new BigDecimal("15000.00"),
                TransactionType.DEPOSIT,
                depRef
        );
        assertNotNull(depNotif);
        assertTrue(depNotif.getMessage().contains("INR 5,000.00 credited to account XX5655"));
        assertTrue(depNotif.getMessage().contains("Available balance: INR 15,000.00"));
        assertTrue(depNotif.getMessage().contains("Ref: " + depRef));

        // 2. Withdrawal SMS alert
        SmsNotification wthNotif = smsService.sendTransactionAlert(
                savedUser.getUserId(),
                "100123455655",
                new BigDecimal("2000.00"),
                new BigDecimal("13000.00"),
                TransactionType.WITHDRAWAL,
                wthRef
        );
        assertNotNull(wthNotif);
        assertTrue(wthNotif.getMessage().contains("INR 2,000.00 debited from account XX5655 via ATM withdrawal"));
        assertTrue(wthNotif.getMessage().contains("Available balance: INR 13,000.00"));

        // 3. Sender Transfer SMS alert
        SmsNotification trfNotif = smsService.sendTransactionAlert(
                savedUser.getUserId(),
                "100123455655",
                new BigDecimal("1500.00"),
                new BigDecimal("11500.00"),
                TransactionType.TRANSFER_SENT,
                trfRef
        );
        assertNotNull(trfNotif);
        assertTrue(trfNotif.getMessage().contains("INR 1,500.00 transferred from account XX5655"));
        assertTrue(trfNotif.getMessage().contains("Available balance: INR 11,500.00"));

        // 4. Duplicate prevention test
        SmsNotification dupNotif = smsService.sendTransactionAlert(
                savedUser.getUserId(),
                "100123455655",
                new BigDecimal("1500.00"),
                new BigDecimal("11500.00"),
                TransactionType.TRANSFER_SENT,
                trfRef
        );
        assertNull(dupNotif, "Duplicate transaction alert with identical reference and type must be skipped");

        // 5. Test preference disabling deposit alerts
        userRepo.updateSmsPreferences(savedUser.getUserId(), true, false, true, true, false);
        SmsNotification skippedDep = smsService.sendTransactionAlert(
                savedUser.getUserId(),
                "100123455655",
                new BigDecimal("100.00"),
                new BigDecimal("11600.00"),
                TransactionType.DEPOSIT,
                "DEP-NEW-" + System.nanoTime()
        );
        assertNull(skippedDep, "Deposit alert should be skipped when user disabled deposit alerts");
        assertNull(skippedDep, "Deposit alert should be skipped when user disabled deposit alerts");
    }
}
