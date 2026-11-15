package com.atm;

import com.atm.database.DatabaseConnection;
import com.atm.exception.AtmException;
import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.OtpRepository;
import com.atm.repository.UserRepository;
import com.atm.service.EmailService;
import com.atm.service.OtpService;
import com.atm.service.RegistrationService;
import com.atm.service.UserProfileService;
import com.atm.util.PasswordHasher;
import com.atm.util.SessionManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class UserProfileServiceTest {

    private static UserRepository userRepository;
    private static AccountRepository accountRepository;
    private static OtpRepository otpRepository;
    private static OtpService otpService;
    private static RegistrationService registrationService;
    private static UserProfileService profileService;

    private static User testUser;
    private static BankAccount testAccount;
    private static SessionManager.Session testSession;
    private static final String INITIAL_PASSWORD = "Password@2026";
    private static final String INITIAL_PIN = "5821";

    @BeforeAll
    static void setup() throws Exception {
        DatabaseConnection.initializeDatabase();
        userRepository = new UserRepository();
        accountRepository = new AccountRepository();
        otpRepository = new OtpRepository();
        EmailService emailService = new EmailService();
        otpService = new OtpService(otpRepository, emailService);
        registrationService = new RegistrationService(userRepository, accountRepository, otpService);
        profileService = new UserProfileService(userRepository, accountRepository, otpService);

        // Create dedicated test user & bank account
        String testEmail = "profile_test_" + System.currentTimeMillis() + "@vaultx.bank";
        testAccount = registrationService.registerUser("Edward Norton", testEmail, INITIAL_PASSWORD, INITIAL_PASSWORD);
        accountRepository.updatePin(testAccount.getAccountId(), PasswordHasher.hashPin(INITIAL_PIN));
        testUser = userRepository.findByEmail(testEmail).orElseThrow();
        testSession = SessionManager.createSession(testUser, testAccount);
    }

    @Test
    @Order(1)
    @DisplayName("Test 1: User Profile introspection returns accurate database records")
    void testGetProfile() throws Exception {
        Map<String, Object> profile = profileService.getProfile(testUser.getUserId(), testAccount.getAccountId());

        assertNotNull(profile);
        assertEquals(testUser.getFullName(), profile.get("fullName"));
        assertEquals(testUser.getEmail(), profile.get("email"));
        assertTrue((Boolean) profile.get("emailVerified"));
        assertEquals(testAccount.getAccountNumber(), profile.get("accountNumber"));
        assertEquals("ACTIVE", profile.get("accountStatus"));
    }

    @Test
    @Order(2)
    @DisplayName("Test 2: Profile update persists changes to both user and bank account")
    void testUpdateProfile() throws Exception {
        String newName = "Edward Harrison Norton";
        String newPhone = "+1-555-0199";
        String newAddress = "742 Evergreen Terrace, Sector 4";

        Map<String, Object> updated = profileService.updateProfile(
                testUser.getUserId(), testAccount.getAccountId(), newName, newPhone, newAddress, testSession);

        assertEquals(newName, updated.get("fullName"));
        assertEquals(newPhone, updated.get("phone"));
        assertEquals(newAddress, updated.get("address"));
        assertEquals(newName, testSession.getHolderName());

        // Verify direct from repository
        User fromDb = userRepository.findById(testUser.getUserId()).orElseThrow();
        assertEquals(newName, fromDb.getFullName());
        assertEquals(newPhone, fromDb.getPhone());
        assertEquals(newAddress, fromDb.getAddress());

        BankAccount accDb = accountRepository.findById(testAccount.getAccountId()).orElseThrow();
        assertEquals(newName, accDb.getHolderName());
    }

    @Test
    @Order(3)
    @DisplayName("Test 3: Password change rejects incorrect current password")
    void testPasswordChangeRejectsWrongCurrent() {
        assertThrows(AtmException.class, () -> profileService.changePassword(
                testUser.getUserId(), testAccount.getAccountId(), "WrongPassword@123", "NewSecretPass@2026", "NewSecretPass@2026", testSession.getSessionId()));
    }

    @Test
    @Order(4)
    @DisplayName("Test 4: Password change rejects identical password reuse")
    void testPasswordChangeRejectsSamePassword() {
        assertThrows(AtmException.class, () -> profileService.changePassword(
                testUser.getUserId(), testAccount.getAccountId(), INITIAL_PASSWORD, INITIAL_PASSWORD, INITIAL_PASSWORD, testSession.getSessionId()));
    }

    @Test
    @Order(5)
    @DisplayName("Test 5: Password change rejects weak password missing uppercase or symbols")
    void testPasswordChangeRejectsWeakPassword() {
        assertThrows(AtmException.class, () -> profileService.changePassword(
                testUser.getUserId(), testAccount.getAccountId(), INITIAL_PASSWORD, "alllowercase123", "alllowercase123", testSession.getSessionId()));
    }

    @Test
    @Order(6)
    @DisplayName("Test 6: Password change successfully updates PBKDF2 hash")
    void testPasswordChangeSuccess() throws Exception {
        String newPass = "VaultX#UpdatedPass99";
        profileService.changePassword(
                testUser.getUserId(), testAccount.getAccountId(), INITIAL_PASSWORD, newPass, newPass, testSession.getSessionId());

        User fromDb = userRepository.findById(testUser.getUserId()).orElseThrow();
        assertTrue(PasswordHasher.verifyPassword(newPass, fromDb.getPasswordHash()));
        assertFalse(PasswordHasher.verifyPassword(INITIAL_PASSWORD, fromDb.getPasswordHash()));
    }

    @Test
    @Order(7)
    @DisplayName("Test 7: PIN change rejects incorrect current PIN")
    void testPinChangeRejectsWrongCurrent() {
        assertThrows(AtmException.class, () -> profileService.changePin(
                testAccount.getAccountId(), testUser.getUserId(), "0000", "7832", "7832"));
    }

    @Test
    @Order(8)
    @DisplayName("Test 8: PIN change rejects weak/sequential/repeating numbers")
    void testPinChangeRejectsWeakPin() {
        // Sequential 1234
        assertThrows(AtmException.class, () -> profileService.changePin(
                testAccount.getAccountId(), testUser.getUserId(), INITIAL_PIN, "1234", "1234"));

        // All identical 0000
        assertThrows(AtmException.class, () -> profileService.changePin(
                testAccount.getAccountId(), testUser.getUserId(), INITIAL_PIN, "0000", "0000"));

        // Descending 4321
        assertThrows(AtmException.class, () -> profileService.changePin(
                testAccount.getAccountId(), testUser.getUserId(), INITIAL_PIN, "4321", "4321"));
    }

    @Test
    @Order(9)
    @DisplayName("Test 9: PIN change successfully updates salted PIN hash")
    void testPinChangeSuccess() throws Exception {
        String newPin = "8394";
        profileService.changePin(testAccount.getAccountId(), testUser.getUserId(), INITIAL_PIN, newPin, newPin);

        BankAccount accDb = accountRepository.findById(testAccount.getAccountId()).orElseThrow();
        assertTrue(PasswordHasher.verifyPin(newPin, accDb.getPinHash()));
        assertFalse(PasswordHasher.verifyPin(INITIAL_PIN, accDb.getPinHash()));
    }

    @Test
    @Order(10)
    @DisplayName("Test 10: Security audit retrieves active session statistics")
    void testGetSecurityInfo() throws Exception {
        Map<String, Object> sec = profileService.getSecurityInfo(testUser.getUserId(), testAccount.getAccountId(), testSession);
        assertNotNull(sec);
        assertTrue((Boolean) sec.get("emailVerified"));
        assertTrue((Integer) sec.get("activeSessionsCount") >= 1);
        assertEquals("ACTIVE", sec.get("accountStatus"));
    }

    @Test
    @Order(11)
    @DisplayName("Test 11: Email change workflow updates email address")
    void testEmailChangeWorkflow() throws Exception {
        String newEmail = "updated_" + System.currentTimeMillis() + "@vaultx.bank";
        profileService.updateEmail(testUser.getUserId(), testAccount.getAccountId(), newEmail);

        User updatedUser = userRepository.findById(testUser.getUserId()).orElseThrow();
        assertEquals(newEmail, updatedUser.getEmail());
    }

    @Test
    @Order(12)
    @DisplayName("Test 12: Logout-all invalidates all active sessions")
    void testLogoutAll() {
        SessionManager.Session extraSession = SessionManager.createSession(testUser, testAccount);
        assertTrue(SessionManager.getSession(extraSession.getSessionId()).isPresent());

        profileService.logoutAll(testUser.getUserId(), testAccount.getAccountId());

        assertTrue(SessionManager.getSession(extraSession.getSessionId()).isEmpty());
        assertTrue(SessionManager.getSession(testSession.getSessionId()).isEmpty());
    }
}
