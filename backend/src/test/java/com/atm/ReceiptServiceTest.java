package com.atm;

import com.atm.database.DatabaseConnection;
import com.atm.exception.AtmException;
import com.atm.exception.ForbiddenException;
import com.atm.exception.ReceiptNotFoundException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.DepositTransaction;
import com.atm.model.Receipt;
import com.atm.model.Transaction;
import com.atm.model.TransactionStatus;
import com.atm.model.TransactionType;
import com.atm.model.Transfer;
import com.atm.model.TransferReceipt;
import com.atm.model.User;
import com.atm.model.WithdrawalTransaction;
import com.atm.repository.AccountRepository;
import com.atm.repository.ReceiptRepository;
import com.atm.repository.TransactionRepository;
import com.atm.repository.TransferRepository;
import com.atm.repository.UserRepository;
import com.atm.service.ATMService;
import com.atm.service.ReceiptService;
import com.atm.service.TransferService;
import com.atm.util.PasswordHasher;
import com.atm.util.ReceiptFormatter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("VaultX Digital ATM Receipt System Test Suite")
public class ReceiptServiceTest {

    private static AccountRepository accountRepository;
    private static TransactionRepository transactionRepository;
    private static TransferRepository transferRepository;
    private static UserRepository userRepository;
    private static ReceiptRepository receiptRepository;
    private static ReceiptService receiptService;
    private static ATMService atmService;
    private static TransferService transferService;

    private static final String ACC_ALICE = "999111222333";
    private static final String ACC_BOB = "999444555666";
    private static final String ACC_EVE = "999777888999";
    private static final String PIN = "1234";

    private static Long aliceAccId;
    private static Long bobAccId;
    private static Long eveAccId;

    @BeforeAll
    public static void setupSuite() throws Exception {
        DatabaseConnection.initializeDatabase();
        accountRepository = new AccountRepository();
        transactionRepository = new TransactionRepository();
        transferRepository = new TransferRepository();
        userRepository = new UserRepository();
        receiptRepository = new ReceiptRepository();
        receiptService = new ReceiptService(receiptRepository, transactionRepository, transferRepository, accountRepository, userRepository);
        atmService = new ATMService();
        transferService = new TransferService();
    }

    @BeforeEach
    public void setupAccounts() throws Exception {
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM transfers WHERE sender_account_id IN (SELECT account_id FROM accounts WHERE account_number LIKE '999%') OR recipient_account_id IN (SELECT account_id FROM accounts WHERE account_number LIKE '999%')");
            stmt.executeUpdate("DELETE FROM transactions WHERE account_id IN (SELECT account_id FROM accounts WHERE account_number LIKE '999%')");
            stmt.executeUpdate("DELETE FROM accounts WHERE account_number LIKE '999%'");
            stmt.executeUpdate("DELETE FROM users WHERE email LIKE '%@test-receipt.com'");
        }

        // Alice
        User userAlice = new User();
        userAlice.setFullName("Alice Johnson");
        userAlice.setEmail("alice@test-receipt.com");
        userAlice.setPasswordHash(PasswordHasher.hashPassword("Password123!"));
        userAlice.setEmailVerified(true);
        userAlice = userRepository.save(userAlice);

        BankAccount bAlice = new BankAccount(null, ACC_ALICE, "Alice Johnson", PasswordHasher.hashPin(PIN),
                BigDecimal.valueOf(1000.00).setScale(2, RoundingMode.HALF_EVEN));
        bAlice.setUserId(userAlice.getUserId());
        bAlice.setAccountStatus(AccountStatus.ACTIVE);
        bAlice = accountRepository.save(bAlice);
        aliceAccId = bAlice.getAccountId();

        // Bob
        User userBob = new User();
        userBob.setFullName("Bob Smith");
        userBob.setEmail("bob@test-receipt.com");
        userBob.setPasswordHash(PasswordHasher.hashPassword("Password123!"));
        userBob.setEmailVerified(true);
        userBob = userRepository.save(userBob);

        BankAccount bBob = new BankAccount(null, ACC_BOB, "Bob Smith", PasswordHasher.hashPin(PIN),
                BigDecimal.valueOf(500.00).setScale(2, RoundingMode.HALF_EVEN));
        bBob.setUserId(userBob.getUserId());
        bBob.setAccountStatus(AccountStatus.ACTIVE);
        bBob = accountRepository.save(bBob);
        bobAccId = bBob.getAccountId();

        // Eve
        User userEve = new User();
        userEve.setFullName("Eve Hacker");
        userEve.setEmail("eve@test-receipt.com");
        userEve.setPasswordHash(PasswordHasher.hashPassword("Password123!"));
        userEve.setEmailVerified(true);
        userEve = userRepository.save(userEve);

        BankAccount bEve = new BankAccount(null, ACC_EVE, "Eve Hacker", PasswordHasher.hashPin(PIN),
                BigDecimal.valueOf(100.00).setScale(2, RoundingMode.HALF_EVEN));
        bEve.setUserId(userEve.getUserId());
        bEve.setAccountStatus(AccountStatus.ACTIVE);
        bEve = accountRepository.save(bEve);
        eveAccId = bEve.getAccountId();
    }

    @Test
    @DisplayName("1. Successful Deposit Receipt generation and verification")
    public void testDepositReceiptSuccess() throws Exception {
        BigDecimal depositAmt = BigDecimal.valueOf(250.00).setScale(2, RoundingMode.HALF_EVEN);
        Transaction tx = atmService.deposit(aliceAccId, depositAmt);

        assertNotNull(tx.getReferenceNumber(), "Transaction must have a generated reference number");
        assertTrue(tx.getReferenceNumber().startsWith("VX-"), "Reference number must start with 'VX-'");

        Receipt receipt = receiptService.getReceipt(tx.getReferenceNumber(), aliceAccId);
        assertNotNull(receipt);
        assertEquals(tx.getReferenceNumber(), receipt.getReferenceNumber());
        assertEquals("DEPOSIT", receipt.getTransactionType());
        assertEquals("SUCCESSFUL", receipt.getStatus());
        assertEquals("•••• 2333", receipt.getMaskedAccountNumber());
        assertEquals("A**** J******", receipt.getAccountHolder());
        assertEquals(depositAmt, receipt.getAmount());
        assertEquals(BigDecimal.valueOf(1250.00).setScale(2, RoundingMode.HALF_EVEN), receipt.getBalanceAfter());
        assertNotNull(receipt.getTransactionDate());
        assertNotNull(receipt.getTransactionTime());
        assertEquals("VaultX", receipt.getBankName());
    }

    @Test
    @DisplayName("2. Successful Withdrawal Receipt generation and verification")
    public void testWithdrawalReceiptSuccess() throws Exception {
        BigDecimal withdrawAmt = BigDecimal.valueOf(300.00).setScale(2, RoundingMode.HALF_EVEN);
        Transaction tx = atmService.withdraw(aliceAccId, withdrawAmt);

        assertNotNull(tx.getReferenceNumber());
        Receipt receipt = receiptService.getReceipt(tx.getReferenceNumber(), aliceAccId);

        assertNotNull(receipt);
        assertEquals("WITHDRAWAL", receipt.getTransactionType());
        assertEquals(withdrawAmt, receipt.getAmount());
        assertEquals(BigDecimal.valueOf(700.00).setScale(2, RoundingMode.HALF_EVEN), receipt.getBalanceAfter());
        assertEquals("•••• 2333", receipt.getMaskedAccountNumber());
    }

    @Test
    @DisplayName("3. Successful Account-to-Account Transfer Receipt generation")
    public void testTransferReceiptSuccess() throws Exception {
        BigDecimal transferAmt = BigDecimal.valueOf(200.00).setScale(2, RoundingMode.HALF_EVEN);
        TransferReceipt transferReceipt = transferService.executeTransfer(aliceAccId, ACC_BOB, transferAmt, PIN, "Project payment", null);

        assertNotNull(transferReceipt.getReferenceNumber());

        // Alice as sender views receipt
        Receipt aliceReceipt = receiptService.getReceipt(transferReceipt.getReferenceNumber(), aliceAccId);
        assertNotNull(aliceReceipt);
        assertEquals("TRANSFER", aliceReceipt.getTransactionType());
        assertTrue(aliceReceipt.getIsSender());
        assertEquals(transferAmt, aliceReceipt.getAmount());
        assertEquals("•••• 2333", aliceReceipt.getSenderMaskedAccount());
        assertEquals("•••• 5666", aliceReceipt.getRecipientMaskedAccount());
        assertEquals("A**** J******", aliceReceipt.getSenderMaskedName());
        assertEquals("B** S****", aliceReceipt.getRecipientMaskedName());
        assertEquals("Project payment", aliceReceipt.getTransferNote());
        // Balance after transfer for Alice (1000 - 200 = 800)
        assertEquals(BigDecimal.valueOf(800.00).setScale(2, RoundingMode.HALF_EVEN), aliceReceipt.getBalanceAfter());

        // Bob as recipient views receipt
        Receipt bobReceipt = receiptService.getReceipt(transferReceipt.getReferenceNumber(), bobAccId);
        assertNotNull(bobReceipt);
        assertFalse(bobReceipt.getIsSender());
        // Balance after transfer for Bob (500 + 200 = 700)
        assertEquals(BigDecimal.valueOf(700.00).setScale(2, RoundingMode.HALF_EVEN), bobReceipt.getBalanceAfter());
    }

    @Test
    @DisplayName("4. Authorization: Unauthorized third party cannot view another user's receipt")
    public void testUnauthorizedUserAccessReceipt() throws Exception {
        Transaction tx = atmService.deposit(aliceAccId, BigDecimal.valueOf(100.00));
        String ref = tx.getReferenceNumber();

        // Eve tries to access Alice's deposit receipt
        assertThrows(ForbiddenException.class, () -> {
            receiptService.getReceipt(ref, eveAccId);
        }, "Eve must be rejected with 403 ForbiddenException when attempting to view Alice's receipt");
    }

    @Test
    @DisplayName("5. Unauthenticated request rejection")
    public void testUnauthenticatedAccess() {
        assertThrows(UnauthorizedException.class, () -> {
            receiptService.getReceipt("VX-20261105-000001", null);
        });
    }

    @Test
    @DisplayName("6. Non-existent reference returns ReceiptNotFoundException (404)")
    public void testNonExistentReference() {
        assertThrows(ReceiptNotFoundException.class, () -> {
            receiptService.getReceipt("VX-99999999-999999", aliceAccId);
        });
    }

    @Test
    @DisplayName("7. Failed or uncommitted transaction cannot produce a success receipt")
    public void testFailedTransactionCannotProduceReceipt() throws Exception {
        // Save a mock failed transaction directly
        try (Connection conn = DatabaseConnection.getConnection()) {
            Transaction failedTx = new DepositTransaction(aliceAccId, BigDecimal.valueOf(50.00), BigDecimal.valueOf(1000.00));
            failedTx.setStatus(TransactionStatus.FAILED);
            failedTx.setReferenceNumber("VX-FAILED-000001");
            transactionRepository.saveWithConnection(conn, failedTx);
        }

        assertThrows(ReceiptNotFoundException.class, () -> {
            receiptService.getReceipt("VX-FAILED-000001", aliceAccId);
        });
    }

    @Test
    @DisplayName("8. Masking formatting utility unit tests")
    public void testMaskingFormatting() {
        assertEquals("•••• 6789", ReceiptFormatter.maskAccountNumber("100123456789"));
        assertEquals("•••• 1234", ReceiptFormatter.maskAccountNumber("1234"));
        assertEquals("A**** J******", ReceiptFormatter.maskName("Alice Johnson"));
        assertEquals("J*** D**", ReceiptFormatter.maskName("John Doe"));
        assertEquals("5,000.00", ReceiptFormatter.formatAmount(new BigDecimal("5000.00")));
        assertEquals("1,23,45,678.90", ReceiptFormatter.formatAmount(new BigDecimal("12345678.90")));
    }

    @Test
    @DisplayName("9. Recent receipts list retrieval")
    public void testRecentReceiptsList() throws Exception {
        atmService.deposit(aliceAccId, BigDecimal.valueOf(100.00));
        atmService.withdraw(aliceAccId, BigDecimal.valueOf(50.00));

        List<Receipt> recent = receiptService.getRecentReceipts(aliceAccId, 10);
        assertNotNull(recent);
        assertTrue(recent.size() >= 2);
        for (Receipt r : recent) {
            assertNotNull(r.getReferenceNumber());
            assertEquals("SUCCESSFUL", r.getStatus());
        }
    }

    @Test
    @DisplayName("10. Receipt lookup by numeric transaction ID and rejection of invalid IDs")
    public void testReceiptByNumericTransactionIdAndInvalidId() throws Exception {
        Transaction tx = atmService.deposit(aliceAccId, BigDecimal.valueOf(300.00));

        Receipt byNumeric = receiptService.getReceipt(String.valueOf(tx.getTransactionId()), aliceAccId);
        assertEquals(tx.getReferenceNumber(), byNumeric.getReferenceNumber());
        assertEquals("DEPOSIT", byNumeric.getTransactionType());

        Receipt byPrefixedId = receiptService.getReceipt("TXN-" + tx.getTransactionId(), aliceAccId);
        assertEquals(tx.getReferenceNumber(), byPrefixedId.getReferenceNumber());

        assertThrows(ReceiptNotFoundException.class, () ->
                receiptService.getReceipt("99999999", aliceAccId));
        assertThrows(ForbiddenException.class, () ->
                receiptService.getReceipt(String.valueOf(tx.getTransactionId()), bobAccId));
    }
}
