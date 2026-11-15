package com.atm;

import com.atm.database.DatabaseConnection;
import com.atm.model.AccountStatus;
import com.atm.model.AnalyticsSummary;
import com.atm.model.BalanceTrendPoint;
import com.atm.model.BankAccount;
import com.atm.model.DailyFrequencyPoint;
import com.atm.model.DepositTransaction;
import com.atm.model.MonthlyTransactionSummary;
import com.atm.model.Transaction;
import com.atm.model.TransactionCategorySummary;
import com.atm.model.TransactionStatus;
import com.atm.model.TransactionType;
import com.atm.model.TransferTransaction;
import com.atm.model.User;
import com.atm.model.WithdrawalTransaction;
import com.atm.repository.AccountRepository;
import com.atm.repository.AnalyticsRepository;
import com.atm.repository.TransactionRepository;
import com.atm.repository.UserRepository;
import com.atm.service.AnalyticsService;
import com.atm.util.PasswordHasher;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Advanced Transaction Analytics Dashboard Test Suite")
public class AnalyticsServiceTest {

    private static AccountRepository accountRepository;
    private static UserRepository userRepository;
    private static TransactionRepository transactionRepository;
    private static AnalyticsRepository analyticsRepository;
    private static AnalyticsService analyticsService;

    private static final String ACC_USER_1 = "777000111222";
    private static final String ACC_USER_2 = "777333444555";
    private static final BigDecimal INITIAL_BAL_1 = new BigDecimal("10000.00");
    private static final BigDecimal INITIAL_BAL_2 = new BigDecimal("5000.00");

    private Long accountId1;
    private Long accountId2;
    private Long userId1;
    private Long userId2;

    @BeforeAll
    public static void setupSuite() {
        DatabaseConnection.initializeDatabase();
        accountRepository = new AccountRepository();
        userRepository = new UserRepository();
        transactionRepository = new TransactionRepository();
        analyticsRepository = new AnalyticsRepository();
        analyticsService = new AnalyticsService(analyticsRepository, accountRepository);
    }

    @BeforeEach
    public void setupData() throws Exception {
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM transactions WHERE account_id IN (SELECT account_id FROM accounts WHERE account_number IN ('" + ACC_USER_1 + "', '" + ACC_USER_2 + "'))");
            stmt.executeUpdate("DELETE FROM accounts WHERE account_number IN ('" + ACC_USER_1 + "', '" + ACC_USER_2 + "')");
            stmt.executeUpdate("DELETE FROM users WHERE email IN ('analytics1@vaultx.local', 'analytics2@vaultx.local')");
        }

        // Create Users
        User u1 = new User(null, "Analytics Tester 1", "analytics1@vaultx.local",
                PasswordHasher.hashPassword("Pass@1234"), true, "+15551111", "Suite 100",
                LocalDateTime.now(), LocalDateTime.now());
        u1 = userRepository.save(u1);
        userId1 = u1.getUserId();

        User u2 = new User(null, "Analytics Tester 2", "analytics2@vaultx.local",
                PasswordHasher.hashPassword("Pass@1234"), true, "+15552222", "Suite 200",
                LocalDateTime.now(), LocalDateTime.now());
        u2 = userRepository.save(u2);
        userId2 = u2.getUserId();

        // Create Bank Accounts
        BankAccount a1 = new BankAccount(null, ACC_USER_1, "Analytics Tester 1", PasswordHasher.hashPin("1234"), INITIAL_BAL_1);
        a1.setUserId(userId1);
        a1.setAccountStatus(AccountStatus.ACTIVE);
        a1 = accountRepository.save(a1);
        accountId1 = a1.getAccountId();

        BankAccount a2 = new BankAccount(null, ACC_USER_2, "Analytics Tester 2", PasswordHasher.hashPin("4321"), INITIAL_BAL_2);
        a2.setUserId(userId2);
        a2.setAccountStatus(AccountStatus.ACTIVE);
        a2 = accountRepository.save(a2);
        accountId2 = a2.getAccountId();
    }

    private void seedSampleTransactions() throws Exception {
        LocalDateTime now = LocalDateTime.now();

        // Account 1:
        // Tx 1: Deposit ₹2,000.00 (completed, 10 days ago)
        DepositTransaction tx1 = new DepositTransaction(accountId1, new BigDecimal("2000.00"), new BigDecimal("12000.00"));
        tx1.setCreatedAt(now.minusDays(10));
        transactionRepository.save(tx1);

        // Tx 2: Withdrawal ₹1,500.00 (completed, 8 days ago)
        WithdrawalTransaction tx2 = new WithdrawalTransaction(accountId1, new BigDecimal("1500.00"), new BigDecimal("10500.00"));
        tx2.setCreatedAt(now.minusDays(8));
        transactionRepository.save(tx2);

        // Tx 3: Transfer Sent ₹1,000.00 to Account 2 (completed, 5 days ago)
        TransferTransaction tx3 = new TransferTransaction(accountId1, TransactionType.TRANSFER_SENT, new BigDecimal("1000.00"), new BigDecimal("9500.00"));
        tx3.setCreatedAt(now.minusDays(5));
        transactionRepository.save(tx3);

        // Matching Transfer Received for Account 2 (completed, 5 days ago)
        TransferTransaction tx3b = new TransferTransaction(accountId2, TransactionType.TRANSFER_RECEIVED, new BigDecimal("1000.00"), new BigDecimal("6000.00"));
        tx3b.setCreatedAt(now.minusDays(5));
        transactionRepository.save(tx3b);

        // Tx 4: Transfer Received ₹500.00 from Account 2 (completed, 3 days ago)
        TransferTransaction tx4 = new TransferTransaction(accountId1, TransactionType.TRANSFER_RECEIVED, new BigDecimal("500.00"), new BigDecimal("10000.00"));
        tx4.setCreatedAt(now.minusDays(3));
        transactionRepository.save(tx4);

        // Tx 5: Deposit ₹3,000.00 (completed, 2 days ago)
        DepositTransaction tx5 = new DepositTransaction(accountId1, new BigDecimal("3000.00"), new BigDecimal("13000.00"));
        tx5.setCreatedAt(now.minusDays(2));
        transactionRepository.save(tx5);

        // Tx 6: FAILED Withdrawal ₹10,000.00 (status = FAILED, 1 day ago) -> MUST BE EXCLUDED!
        WithdrawalTransaction txFailed = new WithdrawalTransaction(accountId1, new BigDecimal("10000.00"), new BigDecimal("13000.00"));
        txFailed.setStatus(TransactionStatus.FAILED);
        txFailed.setCreatedAt(now.minusDays(1));
        transactionRepository.save(txFailed);

        // Tx 7: Old Deposit ₹5,000.00 (completed, 60 days ago)
        DepositTransaction txOld = new DepositTransaction(accountId1, new BigDecimal("5000.00"), new BigDecimal("10000.00"));
        txOld.setCreatedAt(now.minusDays(60));
        transactionRepository.save(txOld);
    }

    @Test
    @DisplayName("Case 1: Total deposits correctly calculated within date range")
    public void testTotalDepositsCalculation() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        AnalyticsSummary summary = analyticsService.getSummary(accountId1, start, end, "Last 30 Days");
        // tx1 (2,000) + tx5 (3,000) = 5,000 (txOld is 60 days ago so outside 30d window)
        assertEquals(new BigDecimal("5000.00"), summary.getTotalDeposits());
        assertEquals(2, summary.getDepositCount());
    }

    @Test
    @DisplayName("Case 2: Total withdrawals correctly calculated within date range")
    public void testTotalWithdrawalsCalculation() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        AnalyticsSummary summary = analyticsService.getSummary(accountId1, start, end, "Last 30 Days");
        // tx2 (1,500) only; failed withdrawal (10,000) is excluded
        assertEquals(new BigDecimal("1500.00"), summary.getTotalWithdrawals());
        assertEquals(1, summary.getWithdrawalCount());
    }

    @Test
    @DisplayName("Case 3: Transfers sent correctly calculated without double counting")
    public void testTransfersSentCalculation() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        AnalyticsSummary summary = analyticsService.getSummary(accountId1, start, end, "Last 30 Days");
        assertEquals(new BigDecimal("1000.00"), summary.getTransfersSent());
        assertEquals(1, summary.getTransferSentCount());
    }

    @Test
    @DisplayName("Case 4: Transfers received correctly calculated")
    public void testTransfersReceivedCalculation() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        AnalyticsSummary summary = analyticsService.getSummary(accountId1, start, end, "Last 30 Days");
        assertEquals(new BigDecimal("500.00"), summary.getTransfersReceived());
        assertEquals(1, summary.getTransferReceivedCount());
    }

    @Test
    @DisplayName("Case 5: Total transaction count reflects only completed transactions in range")
    public void testTotalTransactionCount() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        AnalyticsSummary summary = analyticsService.getSummary(accountId1, start, end, "Last 30 Days");
        // tx1 (dep), tx2 (wth), tx3 (sent), tx4 (rec), tx5 (dep) = 5 completed tx
        assertEquals(5, summary.getTotalTransactions());
    }

    @Test
    @DisplayName("Case 6: Failed or pending transactions are strictly excluded from analytics")
    public void testFailedTransactionsExcluded() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        AnalyticsSummary summary = analyticsService.getSummary(accountId1, start, end, "Last 30 Days");
        // If failed tx (₹10,000) was included, withdrawals would be ₹11,500.00
        assertNotEquals(new BigDecimal("11500.00"), summary.getTotalWithdrawals());
        assertEquals(new BigDecimal("1500.00"), summary.getTotalWithdrawals());
    }

    @Test
    @DisplayName("Case 7: Current balance is authoritative real-time value, not period sum")
    public void testCurrentBalanceIsRealTime() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(7);
        LocalDate end = LocalDate.now();

        AnalyticsSummary summary = analyticsService.getSummary(accountId1, start, end, "Last 7 Days");
        // Current account balance is INITIAL_BAL_1 = 10,000.00
        assertEquals(INITIAL_BAL_1.setScale(2, RoundingMode.HALF_EVEN), summary.getCurrentBalance());
    }

    @Test
    @DisplayName("Case 8: Net flow calculated correctly (Inflow - Outflow)")
    public void testNetFlowCalculation() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        AnalyticsSummary summary = analyticsService.getSummary(accountId1, start, end, "Last 30 Days");
        // Inflow = Deposits (5,000) + Received (500) = 5,500
        // Outflow = Withdrawals (1,500) + Sent (1,000) = 2,500
        // Net Flow = 5,500 - 2,500 = 3,000.00
        assertEquals(new BigDecimal("3000.00"), summary.getNetFlow());
    }

    @Test
    @DisplayName("Case 9: User-specific data isolation: Account 2 only sees its own transactions")
    public void testUserDataIsolation() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        AnalyticsSummary summary2 = analyticsService.getSummary(accountId2, start, end, "Last 30 Days");
        // Account 2 only has 1 transfer received of ₹1,000.00
        assertEquals(1, summary2.getTotalTransactions());
        assertEquals(new BigDecimal("1000.00"), summary2.getTransfersReceived());
        assertEquals(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN), summary2.getTotalDeposits());
        assertEquals(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN), summary2.getTotalWithdrawals());
    }

    @Test
    @DisplayName("Case 10: Empty transaction history returns clean zeroed state without errors")
    public void testEmptyTransactionHistory() throws Exception {
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        AnalyticsSummary summary = analyticsService.getSummary(accountId1, start, end, "Last 30 Days");
        assertEquals(0, summary.getTotalTransactions());
        assertEquals(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN), summary.getTotalDeposits());
        assertEquals(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN), summary.getTotalWithdrawals());
        assertEquals(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN), summary.getTransfersSent());
        assertEquals(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN), summary.getTransfersReceived());
        assertEquals(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN), summary.getNetFlow());
        assertEquals(INITIAL_BAL_1.setScale(2, RoundingMode.HALF_EVEN), summary.getCurrentBalance());
    }

    @Test
    @DisplayName("Case 11: Monthly summaries group by YearMonth correctly")
    public void testMonthlySummariesGrouping() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusMonths(3);
        LocalDate end = LocalDate.now();

        List<MonthlyTransactionSummary> monthly = analyticsService.getMonthlySummaries(accountId1, start, end);
        assertNotNull(monthly);
        assertFalse(monthly.isEmpty());

        // Sum of all monthly transaction counts should equal total completed transactions in that window (6)
        long totalCountAcrossMonths = monthly.stream().mapToLong(MonthlyTransactionSummary::getTransactionCount).sum();
        assertEquals(6, totalCountAcrossMonths);
    }

    @Test
    @DisplayName("Case 12: Category breakdown percentages sum to 100% when transactions exist")
    public void testCategoryBreakdownPercentages() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        List<TransactionCategorySummary> cats = analyticsService.getCategoryBreakdown(accountId1, start, end);
        assertEquals(4, cats.size());

        double totalPct = cats.stream().mapToDouble(TransactionCategorySummary::getPercentage).sum();
        assertEquals(100.0, totalPct, 0.01);
    }

    @Test
    @DisplayName("Case 13: Category breakdown handles zero transactions with 0.0 percentages")
    public void testCategoryBreakdownEmptyState() throws Exception {
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        List<TransactionCategorySummary> cats = analyticsService.getCategoryBreakdown(accountId1, start, end);
        assertEquals(4, cats.size());
        for (TransactionCategorySummary cat : cats) {
            assertEquals(0, cat.getCount());
            assertEquals(0.0, cat.getPercentage(), 0.001);
            assertEquals(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN), cat.getTotalAmount());
        }
    }

    @Test
    @DisplayName("Case 14: Balance trend reconstructs chronological points accurately")
    public void testBalanceTrendPoints() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        List<BalanceTrendPoint> points = analyticsService.getBalanceTrend(accountId1, start, end);
        assertNotNull(points);
        assertFalse(points.isEmpty());

        // The last point's balance should be tx5's balance_after (13,000.00)
        BalanceTrendPoint lastPoint = points.get(points.size() - 1);
        assertEquals(new BigDecimal("13000.00"), lastPoint.getBalance());
    }

    @Test
    @DisplayName("Case 15: Balance trend handles empty history with current balance flat-line")
    public void testBalanceTrendEmptyHistory() throws Exception {
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now();

        List<BalanceTrendPoint> points = analyticsService.getBalanceTrend(accountId1, start, end);
        assertNotNull(points);
        assertEquals(2, points.size());
        assertEquals(INITIAL_BAL_1.setScale(2, RoundingMode.HALF_EVEN), points.get(0).getBalance());
        assertEquals(INITIAL_BAL_1.setScale(2, RoundingMode.HALF_EVEN), points.get(1).getBalance());
    }

    @Test
    @DisplayName("Case 16: Daily frequency points aggregate daily volume and counts")
    public void testDailyFrequencyAggregation() throws Exception {
        seedSampleTransactions();
        LocalDate start = LocalDate.now().minusDays(7);
        LocalDate end = LocalDate.now();

        List<DailyFrequencyPoint> freq = analyticsService.getTransactionFrequency(accountId1, start, end);
        assertNotNull(freq);
        assertEquals(8, freq.size()); // 7 days interval = 8 days inclusive

        long totalCount = freq.stream().mapToLong(DailyFrequencyPoint::getTotalCount).sum();
        assertTrue(totalCount > 0);
    }

    @Test
    @DisplayName("Case 17: Date range preset resolution handles 7d, 30d, 90d, 6m, 12m, and all")
    public void testResolveDateRangePresets() throws Exception {
        LocalDate today = LocalDate.now();

        LocalDate[] r7 = analyticsService.resolveDateRange("7d", null, null);
        assertEquals(today.minusDays(6), r7[0]);
        assertEquals(today, r7[1]);

        LocalDate[] r30 = analyticsService.resolveDateRange("30d", null, null);
        assertEquals(today.minusDays(29), r30[0]);
        assertEquals(today, r30[1]);

        LocalDate[] r90 = analyticsService.resolveDateRange("90d", null, null);
        assertEquals(today.minusDays(89), r90[0]);

        LocalDate[] r6m = analyticsService.resolveDateRange("6m", null, null);
        assertEquals(today.minusMonths(6), r6m[0]);
    }

    @Test
    @DisplayName("Case 18: Inverted custom date ranges are automatically normalized")
    public void testInvertedCustomDateRangeNormalized() throws Exception {
        LocalDate today = LocalDate.now();
        LocalDate earlier = today.minusDays(15);

        // Pass earlier as end, today as start
        LocalDate[] resolved = analyticsService.resolveDateRange(null, today.toString(), earlier.toString());
        assertEquals(earlier, resolved[0]);
        assertEquals(today, resolved[1]);
    }

    @Test
    @DisplayName("Case 19: CSV report generation exports summary metrics and transaction ledger")
    public void testCsvReportGeneration() throws Exception {
        seedSampleTransactions();
        String csv = analyticsService.generateCsvReport(accountId1, "30d", null, null);
        assertNotNull(csv);
        assertTrue(csv.contains("VAULTX ATM SIMULATION SYSTEM - TRANSACTION ANALYTICS REPORT"));
        assertTrue(csv.contains(ACC_USER_1));
        assertTrue(csv.contains("Total Deposits,₹5000.00"));
        assertTrue(csv.contains("Total Withdrawals,₹1500.00"));
        assertTrue(csv.contains("Transfers Sent,₹1000.00"));
        assertTrue(csv.contains("Transfers Received,₹500.00"));
        assertTrue(csv.contains("--- DETAILED TRANSACTION LEDGER ---"));
    }

    @Test
    @DisplayName("Case 20: Complete overview aggregates all 6 cards, 5 charts, and recent activity")
    public void testOverviewCompleteAggregation() throws Exception {
        seedSampleTransactions();
        Map<String, Object> overview = analyticsService.getOverview(accountId1, "30d", null, null);
        assertNotNull(overview);
        assertTrue(overview.containsKey("summary"));
        assertTrue(overview.containsKey("monthly"));
        assertTrue(overview.containsKey("distribution"));
        assertTrue(overview.containsKey("balanceTrend"));
        assertTrue(overview.containsKey("frequency"));
        assertTrue(overview.containsKey("recentActivity"));
        assertEquals(Boolean.TRUE, overview.get("hasActivity"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> recent = (List<Map<String, Object>>) overview.get("recentActivity");
        assertNotNull(recent);
        assertEquals(5, recent.size());
    }
}

