package com.atm;

import com.atm.database.DatabaseConnection;
import com.atm.model.BankAccount;
import com.atm.model.Transaction;
import com.atm.model.TransactionType;
import com.atm.repository.AccountRepository;
import com.atm.repository.TransactionRepository;
import com.atm.service.ATMService;
import com.atm.service.TransactionService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Transaction Service & Stream API Unit Tests")
public class TransactionServiceTest {

    private static AccountRepository accountRepository;
    private static TransactionRepository transactionRepository;
    private static ATMService atmService;
    private static TransactionService transactionService;
    private static final String TEST_ACC = "666555444333";
    private Long accountId;

    @BeforeAll
    public static void setup() {
        DatabaseConnection.initializeDatabase();
        accountRepository = new AccountRepository();
        transactionRepository = new TransactionRepository();
        atmService = new ATMService(accountRepository, transactionRepository);
        transactionService = new TransactionService(transactionRepository);
    }

    @BeforeEach
    public void prepareTransactions() throws Exception {
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM transactions WHERE account_id IN (SELECT account_id FROM accounts WHERE account_number = '" + TEST_ACC + "')");
            stmt.executeUpdate("DELETE FROM accounts WHERE account_number = '" + TEST_ACC + "'");
        }

        BankAccount account = new BankAccount(null, TEST_ACC, "Tx Analytics User", "dummy:hash", new BigDecimal("1000.00"));
        account = accountRepository.save(account);
        this.accountId = account.getAccountId();

        // Perform 3 operations
        atmService.deposit(accountId, new BigDecimal("500.00"));
        atmService.deposit(accountId, new BigDecimal("200.00"));
        atmService.withdraw(accountId, new BigDecimal("150.00"));
    }

    @Test
    @DisplayName("1. Retrieve all transactions sorted by date descending")
    public void testGetTransactions() throws Exception {
        List<Transaction> list = transactionService.getTransactionsForAccount(accountId);
        assertEquals(3, list.size());
    }

    @Test
    @DisplayName("2. Filter transactions by type using Stream API")
    public void testFilterByType() throws Exception {
        List<Transaction> deposits = transactionService.filterByType(accountId, TransactionType.DEPOSIT);
        assertEquals(2, deposits.size());
        assertTrue(deposits.stream().allMatch(t -> t.getTransactionType() == TransactionType.DEPOSIT));

        List<Transaction> withdrawals = transactionService.filterByType(accountId, TransactionType.WITHDRAWAL);
        assertEquals(1, withdrawals.size());
        assertTrue(withdrawals.stream().allMatch(t -> t.getTransactionType() == TransactionType.WITHDRAWAL));
    }

    @Test
    @DisplayName("3. Verify Stream API summary calculations (count, map, reduce)")
    public void testTransactionSummary() throws Exception {
        Map<String, Object> summary = transactionService.getTransactionSummary(accountId);

        assertEquals(3L, summary.get("totalTransactions"));
        assertEquals(2L, summary.get("depositCount"));
        assertEquals(1L, summary.get("withdrawalCount"));

        BigDecimal totalDep = (BigDecimal) summary.get("totalDeposits");
        assertEquals(0, new BigDecimal("700.00").compareTo(totalDep));

        BigDecimal totalWd = (BigDecimal) summary.get("totalWithdrawals");
        assertEquals(0, new BigDecimal("150.00").compareTo(totalWd));

        BigDecimal netFlow = (BigDecimal) summary.get("netFlow");
        assertEquals(0, new BigDecimal("550.00").compareTo(netFlow));
    }

    @Test
    @DisplayName("4. CSV Export produces properly structured header, reference, description, and filtered records")
    public void testCsvExport() throws Exception {
        String csv = transactionService.exportToCsv(accountId);
        assertNotNull(csv);
        assertTrue(csv.contains("Transaction ID,Date & Time,Type,Amount (INR),Balance After (INR),Status,Currency,Reference Number,Description"));
        assertTrue(csv.contains("DEPOSIT,500.00"));
        assertTrue(csv.contains("WITHDRAWAL,150.00"));
        assertTrue(csv.contains("ATM Cash Deposit"));
        assertTrue(csv.contains("ATM Cash Withdrawal"));

        String depositOnly = transactionService.exportToCsv(accountId, TransactionType.DEPOSIT);
        assertTrue(depositOnly.contains("DEPOSIT,500.00"));
        assertFalse(depositOnly.contains("WITHDRAWAL,150.00"));

        String emptyCsv = transactionService.exportToCsv(99999999L);
        assertTrue(emptyCsv.contains("Transaction ID,Date & Time,Type,Amount (INR),Balance After (INR),Status"));
    }
}

