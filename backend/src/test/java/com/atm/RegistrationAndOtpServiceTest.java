package com.atm;

import com.atm.database.DatabaseConnection;
import com.atm.exception.AtmException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.OtpRepository;
import com.atm.repository.UserRepository;
import com.atm.service.AuthenticationService;
import com.atm.service.EmailService;
import com.atm.service.OtpService;
import com.atm.service.PasswordResetService;
import com.atm.service.RegistrationService;
import com.atm.util.PasswordHasher;
import com.atm.util.SessionManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.sql.Connection;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration Test Suite for User Registration, Authentication, and Recovery without OTP requirements.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class RegistrationAndOtpServiceTest {

    private static UserRepository userRepository;
    private static AccountRepository accountRepository;
    private static OtpRepository otpRepository;
    private static OtpService otpService;
    private static RegistrationService registrationService;
    private static PasswordResetService passwordResetService;
    private static AuthenticationService authService;

    @BeforeAll
    static void setUp() {
        DatabaseConnection.initializeDatabase();
        userRepository = new UserRepository();
        accountRepository = new AccountRepository();
        otpRepository = new OtpRepository();
        EmailService emailService = new EmailService();
        otpService = new OtpService(otpRepository, emailService);
        registrationService = new RegistrationService(userRepository, accountRepository, otpService);
        passwordResetService = new PasswordResetService(userRepository, otpService);
        authService = new AuthenticationService(accountRepository, userRepository);
    }

    @Test
    @Order(1)
    @DisplayName("Test 1: User Signup creates active user and bank account directly without OTP")
    void testDirectRegistration() throws Exception {
        String email = "direct_" + System.currentTimeMillis() + "@vaultx.bank";
        BankAccount account = registrationService.registerUser("David Miller", email, "SecurePass@2026", "SecurePass@2026");

        assertNotNull(account);
        assertNotNull(account.getAccountNumber());
        assertEquals(12, account.getAccountNumber().length());
        assertTrue(account.getAccountNumber().startsWith("100"));
        assertEquals("David Miller", account.getHolderName());

        User user = userRepository.findByEmail(email).orElseThrow();
        assertEquals("David Miller", user.getFullName());
        assertEquals(email, user.getEmail());

        // Can log in immediately
        SessionManager.Session session = authService.authenticateByEmail(email, "SecurePass@2026");
        assertNotNull(session);
        assertEquals(account.getAccountNumber(), session.getAccountNumber());
    }

    @Test
    @Order(2)
    @DisplayName("Test 2: Signup rejects mismatched passwords and weak passwords")
    void testSignupValidation() {
        assertThrows(AtmException.class, () ->
            registrationService.registerUser("Short Pwd", "short@vaultx.bank", "123", "123"));

        assertThrows(AtmException.class, () ->
            registrationService.registerUser("Mismatch Pwd", "mismatch@vaultx.bank", "Password@123", "Different@123"));

        assertThrows(AtmException.class, () ->
            registrationService.registerUser("Invalid Mail", "notanemail", "Password@123", "Password@123"));
    }

    @Test
    @Order(3)
    @DisplayName("Test 3: Duplicate email registration is prevented")
    void testDuplicateEmail() throws Exception {
        String email = "dup_" + System.currentTimeMillis() + "@vaultx.bank";
        registrationService.registerUser("First User", email, "VaultX@2026", "VaultX@2026");

        assertThrows(AtmException.class, () ->
            registrationService.registerUser("Second User", email, "VaultX@2026", "VaultX@2026"));
    }

    @Test
    @Order(4)
    @DisplayName("Test 4: Existing unverified account can log in directly without email verification")
    void testUnverifiedUserCanLogin() throws Exception {
        String email = "unverified_" + System.currentTimeMillis() + "@vaultx.bank";
        User u = new User();
        u.setFullName("Unverified User");
        u.setEmail(email);
        u.setPasswordHash(PasswordHasher.hashPassword("Password@2026"));
        u.setEmailVerified(false); // Explicitly unverified
        User saved = userRepository.save(u);
        assertFalse(saved.isEmailVerified());

        // Attempt login with valid credentials
        SessionManager.Session session = authService.authenticateByEmail(email, "Password@2026");
        assertNotNull(session);
        assertEquals("Unverified User", session.getHolderName());

        // Verify that the user record in database preserves email_verified = false
        User refetched = userRepository.findById(saved.getUserId()).orElseThrow();
        assertFalse(refetched.isEmailVerified(), "Should preserve email_verified=false without automatically overwriting");
    }

    @Test
    @Order(5)
    @DisplayName("Test 5: Password Reset via Email OTP remains functional when configured")
    void testPasswordResetFlow() throws Exception {
        String email = "reset_" + System.currentTimeMillis() + "@vaultx.bank";
        registrationService.registerUser("Reset Tester", email, "OldPass@123", "OldPass@123");

        // Request reset
        passwordResetService.requestPasswordReset(email);

        var resetOtpRecord = otpRepository.findLatestActive(email, "PASSWORD_RESET").orElseThrow();
        String testOtp = "998877";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("UPDATE otp_verifications SET otp_hash = '" + PasswordHasher.hashOtp(testOtp) + "' WHERE verification_id = " + resetOtpRecord.getVerificationId());
        }

        // Reset password
        boolean resetSuccess = passwordResetService.resetPassword(email, testOtp, "NewBrandNewPass@2026", "NewBrandNewPass@2026");
        assertTrue(resetSuccess);

        // Verify login with new password succeeds
        SessionManager.Session session = authService.authenticateByEmail(email, "NewBrandNewPass@2026");
        assertNotNull(session);

        // Verify old password fails
        assertThrows(UnauthorizedException.class, () -> authService.authenticateByEmail(email, "OldPass@123"));
    }
}
