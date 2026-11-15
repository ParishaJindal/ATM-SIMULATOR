package com.atm;

import com.atm.database.DatabaseConnection;
import com.atm.exception.InsufficientBalanceException;
import com.atm.exception.InvalidAmountException;
import com.atm.model.BankAccount;
import com.atm.model.Transaction;
import com.atm.model.TransactionType;
import com.atm.repository.AccountRepository;
import com.atm.repository.TransactionRepository;
import com.atm.service.ATMService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ATM Service Unit Tests")
public class ATMServiceTest {

    private static AccountRepository accountRepository;
    private static TransactionRepository transactionRepository;
    private static ATMService atmService;
    private static final String TEST_ACC = "777444333222";
    private Long accountId;

    @BeforeAll
    public static void setup() {
        DatabaseConnection.initializeDatabase();
        accountRepository = new AccountRepository();
        transactionRepository = new TransactionRepository();
        atmService = new ATMService(accountRepository, transactionRepository);
    }

    @BeforeEach
    public void prepareAccount() throws Exception {
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM transactions WHERE account_id IN (SELECT account_id FROM accounts WHERE account_number = '" + TEST_ACC + "')");
            stmt.executeUpdate("DELETE FROM accounts WHERE account_number = '" + TEST_ACC + "'");
        }

        BankAccount account = new BankAccount(null, TEST_ACC, "Banking Test User", "dummy:hash", new BigDecimal("500.00"));
        account = accountRepository.save(account);
        this.accountId = account.getAccountId();
    }

    @Test
    @DisplayName("1. Check initial account balance")
    public void testCheckBalance() throws Exception {
        BigDecimal balance = atmService.checkBalance(accountId);
        assertEquals(0, new BigDecimal("500.00").compareTo(balance));
    }

    @Test
    @DisplayName("2. Deposit money increases balance and writes transaction record")
    public void testDeposit() throws Exception {
        Transaction tx = atmService.deposit(accountId, new BigDecimal("250.50"));

        assertNotNull(tx);
        assertEquals(TransactionType.DEPOSIT, tx.getTransactionType());
        assertEquals(0, new BigDecimal("250.50").compareTo(tx.getAmount()));
        assertEquals(0, new BigDecimal("750.50").compareTo(tx.getBalanceAfter()));

        BigDecimal currentBalance = atmService.checkBalance(accountId);
        assertEquals(0, new BigDecimal("750.50").compareTo(currentBalance));
    }

    @Test
    @DisplayName("3. Withdraw money with sufficient funds decreases balance")
    public void testWithdrawSuccess() throws Exception {
        Transaction tx = atmService.withdraw(accountId, new BigDecimal("200.00"));

        assertNotNull(tx);
        assertEquals(TransactionType.WITHDRAWAL, tx.getTransactionType());
        assertEquals(0, new BigDecimal("200.00").compareTo(tx.getAmount()));
        assertEquals(0, new BigDecimal("300.00").compareTo(tx.getBalanceAfter()));

        BigDecimal currentBalance = atmService.checkBalance(accountId);
        assertEquals(0, new BigDecimal("300.00").compareTo(currentBalance));
    }

    @Test
    @DisplayName("4. Withdraw with insufficient funds throws InsufficientBalanceException and does not alter balance")
    public void testWithdrawInsufficientFunds() throws Exception {
        assertThrows(InsufficientBalanceException.class, () -> {
            atmService.withdraw(accountId, new BigDecimal("600.00"));
        });

        // Verify balance remains unchanged at $500.00
        BigDecimal currentBalance = atmService.checkBalance(accountId);
        assertEquals(0, new BigDecimal("500.00").compareTo(currentBalance));
    }

    @Test
    @DisplayName("5. Zero or negative deposit amount throws InvalidAmountException")
    public void testInvalidDepositAmount() {
        assertThrows(InvalidAmountException.class, () -> atmService.deposit(accountId, BigDecimal.ZERO));
        assertThrows(InvalidAmountException.class, () -> atmService.deposit(accountId, new BigDecimal("-50.00")));
    }

    @Test
    @DisplayName("6. Zero or negative withdrawal amount throws InvalidAmountException")
    public void testInvalidWithdrawalAmount() {
        assertThrows(InvalidAmountException.class, () -> atmService.withdraw(accountId, BigDecimal.ZERO));
        assertThrows(InvalidAmountException.class, () -> atmService.withdraw(accountId, new BigDecimal("-100.00")));
    }
}

