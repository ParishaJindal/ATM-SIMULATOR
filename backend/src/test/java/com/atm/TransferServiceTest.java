package com.atm;

import com.atm.database.DatabaseConnection;
import com.atm.exception.AccountLockedException;
import com.atm.exception.InsufficientBalanceException;
import com.atm.exception.InvalidAmountException;
import com.atm.exception.InvalidPinException;
import com.atm.exception.InvalidRecipientException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.Transaction;
import com.atm.model.TransactionType;
import com.atm.model.Transfer;
import com.atm.model.TransferReceipt;
import com.atm.repository.AccountRepository;
import com.atm.repository.TransactionRepository;
import com.atm.repository.TransferRepository;
import com.atm.service.TransferService;
import com.atm.util.PasswordHasher;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Money Transfer Service Comprehensive Test Suite")
public class TransferServiceTest {

    private static AccountRepository accountRepository;
    private static TransactionRepository transactionRepository;
    private static TransferRepository transferRepository;
    private static TransferService transferService;

    private static final String SENDER_ACC = "888111222333";
    private static final String RECIPIENT_ACC = "888444555666";
    private static final String INACTIVE_ACC = "888777888999";
    private static final String TEST_PIN = "5678";

    private Long senderId;
    private Long recipientId;
    private Long inactiveId;

    @BeforeAll
    public static void setupSuite() {
        DatabaseConnection.initializeDatabase();
        accountRepository = new AccountRepository();
        transactionRepository = new TransactionRepository();
        transferRepository = new TransferRepository();
        transferService = new TransferService(accountRepository, transactionRepository, transferRepository);
    }

    @BeforeEach
    public void setupAccounts() throws Exception {
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM transfers WHERE sender_account_id IN (SELECT account_id FROM accounts WHERE account_number IN ('"
                    + SENDER_ACC + "', '" + RECIPIENT_ACC + "', '" + INACTIVE_ACC + "')) OR recipient_account_id IN (SELECT account_id FROM accounts WHERE account_number IN ('"
                    + SENDER_ACC + "', '" + RECIPIENT_ACC + "', '" + INACTIVE_ACC + "'))");
            stmt.executeUpdate("DELETE FROM transactions WHERE account_id IN (SELECT account_id FROM accounts WHERE account_number IN ('"
                    + SENDER_ACC + "', '" + RECIPIENT_ACC + "', '" + INACTIVE_ACC + "'))");
            stmt.executeUpdate("DELETE FROM accounts WHERE account_number IN ('" + SENDER_ACC + "', '" + RECIPIENT_ACC + "', '" + INACTIVE_ACC + "')");
        }

        String pinHash = PasswordHasher.hashPin(TEST_PIN);

        BankAccount sender = new BankAccount(null, SENDER_ACC, "David Miller", pinHash, new BigDecimal("2000.00"));
        sender = accountRepository.save(sender);
        senderId = sender.getAccountId();

        BankAccount recipient = new BankAccount(null, RECIPIENT_ACC, "Emma Watson", pinHash, new BigDecimal("1000.00"));
        recipient = accountRepository.save(recipient);
        recipientId = recipient.getAccountId();

        BankAccount inactive = new BankAccount(null, INACTIVE_ACC, "Frank Castle", pinHash, new BigDecimal("500.00"));
        inactive.setAccountStatus(AccountStatus.SUSPENDED);
        inactive = accountRepository.save(inactive);
        inactiveId = inactive.getAccountId();
    }

    @Test
    @DisplayName("1. Recipient validation succeeds and returns masked privacy details")
    public void testValidateRecipient_Success() throws Exception {
        Map<String, Object> validation = transferService.validateRecipient(senderId, RECIPIENT_ACC);

        assertNotNull(validation);
        assertTrue((Boolean) validation.get("valid"));
        assertEquals("E*** W*****", validation.get("recipientNameMasked"));
        assertEquals("•••• •••• 5666", validation.get("recipientAccountMasked"));
        assertEquals(RECIPIENT_ACC, validation.get("recipientAccountNumber"));
    }

    @Test
    @DisplayName("2. Transfer to self is strictly forbidden")
    public void testValidateRecipient_CannotTransferToSelf() {
        assertThrows(InvalidRecipientException.class, () -> {
            transferService.validateRecipient(senderId, SENDER_ACC);
        });
    }

    @Test
    @DisplayName("3. Non-existent recipient account throws InvalidRecipientException")
    public void testValidateRecipient_NonExistent() {
        assertThrows(InvalidRecipientException.class, () -> {
            transferService.validateRecipient(senderId, "999999999999");
        });
    }

    @Test
    @DisplayName("4. Inactive or suspended recipient throws InvalidRecipientException")
    public void testValidateRecipient_Inactive() {
        assertThrows(InvalidRecipientException.class, () -> {
            transferService.validateRecipient(senderId, INACTIVE_ACC);
        });
    }

    @Test
    @DisplayName("5. Successful atomic transfer debits sender, credits recipient, and creates audit records")
    public void testExecuteTransfer_Success() throws Exception {
        BigDecimal amount = new BigDecimal("450.00");
        String note = "Office Lunch Settlement";
        String idempotencyKey = UUID.randomUUID().toString();

        TransferReceipt receipt = transferService.executeTransfer(
                senderId, RECIPIENT_ACC, amount, TEST_PIN, note, idempotencyKey
        );

        assertNotNull(receipt);
        assertTrue(receipt.getReferenceNumber().startsWith("TXF-2026-"));
        assertEquals("SUCCESS", receipt.getStatus());
        assertEquals(new BigDecimal("450.00").setScale(2, RoundingMode.HALF_EVEN), receipt.getAmount());
        assertEquals(new BigDecimal("0.00").setScale(2, RoundingMode.HALF_EVEN), receipt.getFee());
        assertEquals(new BigDecimal("1550.00").setScale(2, RoundingMode.HALF_EVEN), receipt.getUpdatedBalance());
        assertEquals(note, receipt.getNote());

        // Verify sender and recipient updated balances in DB
        BankAccount updatedSender = accountRepository.findById(senderId).orElseThrow();
        BankAccount updatedRecipient = accountRepository.findById(recipientId).orElseThrow();

        assertEquals(new BigDecimal("1550.00").setScale(2, RoundingMode.HALF_EVEN), updatedSender.getBalance());
        assertEquals(new BigDecimal("1450.00").setScale(2, RoundingMode.HALF_EVEN), updatedRecipient.getBalance());

        // Verify transfer table record
        List<Transfer> transfers = transferRepository.findByAccountId(senderId);
        assertFalse(transfers.isEmpty());
        Transfer savedTransfer = transfers.get(0);
        assertEquals(receipt.getReferenceNumber(), savedTransfer.getReferenceNumber());
        assertEquals(0, amount.compareTo(savedTransfer.getAmount()));

        // Verify audit transactions for both sender (TRANSFER_SENT) and recipient (TRANSFER_RECEIVED)
        List<Transaction> senderTxList = transactionRepository.findByAccountId(senderId);
        assertTrue(senderTxList.stream().anyMatch(t -> t.getTransactionType() == TransactionType.TRANSFER_SENT
                && t.getAmount().compareTo(amount) == 0));

        List<Transaction> recipientTxList = transactionRepository.findByAccountId(recipientId);
        assertTrue(recipientTxList.stream().anyMatch(t -> t.getTransactionType() == TransactionType.TRANSFER_RECEIVED
                && t.getAmount().compareTo(amount) == 0));
    }

    @Test
    @DisplayName("6. Insufficient sender balance rejects transfer with zero balance change")
    public void testExecuteTransfer_InsufficientBalance() throws Exception {
        BigDecimal hugeAmount = new BigDecimal("5000.00");

        assertThrows(InsufficientBalanceException.class, () -> {
            transferService.executeTransfer(senderId, RECIPIENT_ACC, hugeAmount, TEST_PIN, "Too large", null);
        });

        // Verify neither account was touched
        BankAccount sender = accountRepository.findById(senderId).orElseThrow();
        BankAccount recipient = accountRepository.findById(recipientId).orElseThrow();
        assertEquals(new BigDecimal("2000.00").setScale(2, RoundingMode.HALF_EVEN), sender.getBalance());
        assertEquals(new BigDecimal("1000.00").setScale(2, RoundingMode.HALF_EVEN), recipient.getBalance());
    }

    @Test
    @DisplayName("7. Invalid ATM PIN rejects transfer and increments failed attempts")
    public void testExecuteTransfer_InvalidPin() throws Exception {
        assertThrows(InvalidPinException.class, () -> {
            transferService.executeTransfer(senderId, RECIPIENT_ACC, new BigDecimal("100.00"), "0000", null, null);
        });

        BankAccount sender = accountRepository.findById(senderId).orElseThrow();
        assertEquals(1, sender.getFailedAttempts());
        assertEquals(new BigDecimal("2000.00").setScale(2, RoundingMode.HALF_EVEN), sender.getBalance());
    }

    @Test
    @DisplayName("8. Three failed PIN attempts locks the sender account")
    public void testExecuteTransfer_AccountLockout() throws Exception {
        for (int i = 0; i < 2; i++) {
            assertThrows(InvalidPinException.class, () -> {
                transferService.executeTransfer(senderId, RECIPIENT_ACC, new BigDecimal("50.00"), "1111", null, null);
            });
        }

        // 3rd attempt locks the account
        assertThrows(AccountLockedException.class, () -> {
            transferService.executeTransfer(senderId, RECIPIENT_ACC, new BigDecimal("50.00"), "1111", null, null);
        });

        BankAccount sender = accountRepository.findById(senderId).orElseThrow();
        assertEquals(AccountStatus.LOCKED, sender.getAccountStatus());
    }

    @Test
    @DisplayName("9. Zero or negative amount throws InvalidAmountException")
    public void testExecuteTransfer_InvalidAmount() {
        assertThrows(InvalidAmountException.class, () -> {
            transferService.executeTransfer(senderId, RECIPIENT_ACC, BigDecimal.ZERO, TEST_PIN, null, null);
        });
        assertThrows(InvalidAmountException.class, () -> {
            transferService.executeTransfer(senderId, RECIPIENT_ACC, new BigDecimal("-100.00"), TEST_PIN, null, null);
        });
    }

    @Test
    @DisplayName("10. Amount exceeding simulation limit of $50,000.00 throws InvalidAmountException")
    public void testExecuteTransfer_ExceedsLimit() {
        assertThrows(InvalidAmountException.class, () -> {
            transferService.executeTransfer(senderId, RECIPIENT_ACC, new BigDecimal("50000.01"), TEST_PIN, null, null);
        });
    }

    @Test
    @DisplayName("11. Idempotency key prevents double debit on retried submissions")
    public void testExecuteTransfer_IdempotencyKey() throws Exception {
        String key = "IDEMP-" + UUID.randomUUID();
        BigDecimal amount = new BigDecimal("300.00");

        // 1st invocation
        TransferReceipt r1 = transferService.executeTransfer(senderId, RECIPIENT_ACC, amount, TEST_PIN, "Trip share", key);
        assertNotNull(r1);
        assertEquals(new BigDecimal("1700.00").setScale(2, RoundingMode.HALF_EVEN), r1.getUpdatedBalance());

        // 2nd duplicate invocation with same idempotency key
        TransferReceipt r2 = transferService.executeTransfer(senderId, RECIPIENT_ACC, amount, TEST_PIN, "Trip share", key);
        assertNotNull(r2);
        assertEquals(r1.getReferenceNumber(), r2.getReferenceNumber());

        // Verify balance was debited ONLY ONCE
        BankAccount sender = accountRepository.findById(senderId).orElseThrow();
        BankAccount recipient = accountRepository.findById(recipientId).orElseThrow();
        assertEquals(new BigDecimal("1700.00").setScale(2, RoundingMode.HALF_EVEN), sender.getBalance());
        assertEquals(new BigDecimal("1300.00").setScale(2, RoundingMode.HALF_EVEN), recipient.getBalance());
    }

    @Test
    @DisplayName("12. Mutual concurrent transfers run without deadlocks and preserve total system funds")
    public void testConcurrency_MutualTransfers_ZeroDeadlocks() throws Exception {
        final BigDecimal initialTotal = new BigDecimal("3000.00").setScale(2, RoundingMode.HALF_EVEN);
        final int numThreads = 10;
        final int iterationsPerThread = 5;

        ExecutorService executor = Executors.newFixedThreadPool(numThreads);
        CountDownLatch latch = new CountDownLatch(numThreads);
        AtomicInteger successCount = new AtomicInteger(0);

        for (int i = 0; i < numThreads; i++) {
            final boolean senderToRecipient = (i % 2 == 0);
            executor.submit(() -> {
                try {
                    for (int j = 0; j < iterationsPerThread; j++) {
                        BigDecimal transferAmt = new BigDecimal("10.00");
                        try {
                            if (senderToRecipient) {
                                transferService.executeTransfer(senderId, RECIPIENT_ACC, transferAmt, TEST_PIN, "Auto A->B", null);
                            } else {
                                transferService.executeTransfer(recipientId, SENDER_ACC, transferAmt, TEST_PIN, "Auto B->A", null);
                            }
                            successCount.incrementAndGet();
                        } catch (Exception ignored) {
                            // Any business reject (e.g. balance) is safe; deadlock would hang
                        }
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        boolean finishedCleanly = latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();
        assertTrue(finishedCleanly, "Transfers must complete cleanly without deadlocking!");

        // Total funds conservation check: Balance(Sender) + Balance(Recipient) == $3000.00
        BankAccount finalSender = accountRepository.findById(senderId).orElseThrow();
        BankAccount finalRecipient = accountRepository.findById(recipientId).orElseThrow();
        BigDecimal finalTotal = finalSender.getBalance().add(finalRecipient.getBalance()).setScale(2, RoundingMode.HALF_EVEN);

        assertEquals(initialTotal, finalTotal, "Total money across sender and recipient must be 100% conserved!");
    }
}
