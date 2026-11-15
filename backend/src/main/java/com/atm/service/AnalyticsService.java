package com.atm.service;

import com.atm.exception.AccountNotFoundException;
import com.atm.exception.AtmException;
import com.atm.model.AnalyticsSummary;
import com.atm.model.BalanceTrendPoint;
import com.atm.model.BankAccount;
import com.atm.model.DailyFrequencyPoint;
import com.atm.model.MonthlyTransactionSummary;
import com.atm.model.Transaction;
import com.atm.model.TransactionCategorySummary;
import com.atm.model.TransactionType;
import com.atm.repository.AccountRepository;
import com.atm.repository.AnalyticsRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Service orchestrating financial analytics, data aggregation, time-series analysis,
 * and Stream API operations.
 *
 * Demonstrates: Java 21 Stream API (filter, map, collect, groupingBy, reduce, count),
 * Lambda Expressions, Method References, Collections Framework, and BigDecimal precision.
 */
public class AnalyticsService {

    private final AnalyticsRepository analyticsRepository;
    private final AccountRepository accountRepository;

    private static final DateTimeFormatter MONTH_LABEL_FMT = DateTimeFormatter.ofPattern("MMM yyyy");
    private static final DateTimeFormatter DATE_LABEL_FMT = DateTimeFormatter.ofPattern("dd MMM");
    private static final DateTimeFormatter DATE_TIME_LABEL_FMT = DateTimeFormatter.ofPattern("dd MMM HH:mm");

    public AnalyticsService() {
        this.analyticsRepository = new AnalyticsRepository();
        this.accountRepository = new AccountRepository();
    }

    public AnalyticsService(AnalyticsRepository analyticsRepository, AccountRepository accountRepository) {
        this.analyticsRepository = analyticsRepository;
        this.accountRepository = accountRepository;
    }

    /**
     * Helper to resolve start and end dates from preset string or custom inputs.
     * Presets supported: 7d, 30d (default), 90d, 6m, 12m/1y, all.
     */
    public LocalDate[] resolveDateRange(String preset, String customStart, String customEnd) throws AtmException {
        LocalDate today = LocalDate.now();

        if (customStart != null && !customStart.trim().isEmpty() && customEnd != null && !customEnd.trim().isEmpty()) {
            try {
                LocalDate start = LocalDate.parse(customStart.trim());
                LocalDate end = LocalDate.parse(customEnd.trim());
                if (start.isAfter(end)) {
                    // Gracefully flip if inverted
                    return new LocalDate[]{end, start};
                }
                return new LocalDate[]{start, end};
            } catch (Exception e) {
                throw new AtmException("Invalid custom date format. Expected yyyy-MM-dd.", 400);
            }
        }

        if (preset == null || preset.trim().isEmpty()) {
            preset = "30d";
        }

        return switch (preset.toLowerCase().trim()) {
            case "7d" -> new LocalDate[]{today.minusDays(6), today};
            case "30d" -> new LocalDate[]{today.minusDays(29), today};
            case "90d" -> new LocalDate[]{today.minusDays(89), today};
            case "6m" -> new LocalDate[]{today.minusMonths(6), today};
            case "12m", "1y" -> new LocalDate[]{today.minusYears(1), today};
            case "all" -> new LocalDate[]{LocalDate.of(2020, 1, 1), today};
            default -> new LocalDate[]{today.minusDays(29), today};
        };
    }

    /**
     * Resolves human-readable label for the date range.
     */
    public String resolvePeriodLabel(String preset, LocalDate start, LocalDate end) {
        if (preset != null && !preset.trim().isEmpty()) {
            return switch (preset.toLowerCase().trim()) {
                case "7d" -> "Last 7 Days";
                case "30d" -> "Last 30 Days";
                case "90d" -> "Last 90 Days";
                case "6m" -> "Last 6 Months";
                case "12m", "1y" -> "Last 12 Months";
                case "all" -> "All Time";
                default -> start.format(DATE_LABEL_FMT) + " - " + end.format(DATE_LABEL_FMT);
            };
        }
        return start.format(DATE_LABEL_FMT) + " - " + end.format(DATE_LABEL_FMT);
    }

    /**
     * Calculates summary metrics for the 6 summary cards.
     * Demonstrates: Stream filter, map, reduce, count, and BigDecimal addition.
     */
    public AnalyticsSummary getSummary(Long accountId, LocalDate startDate, LocalDate endDate, String periodLabel)
            throws SQLException, AtmException {

        BankAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Bank account record not found."));

        LocalDateTime startDt = startDate.atStartOfDay();
        LocalDateTime endDt = endDate.atTime(LocalTime.MAX);

        List<Transaction> transactions = analyticsRepository.findCompletedByAccountAndDateRange(accountId, startDt, endDt);

        AnalyticsSummary summary = new AnalyticsSummary();
        summary.setAccountId(accountId);
        summary.setAccountNumber(account.getAccountNumber());
        summary.setHolderName(account.getHolderName());
        summary.setCurrentBalance(account.getBalance()); // Real-time balance directly from persistent account record
        summary.setStartDate(startDate);
        summary.setEndDate(endDate);
        summary.setPeriodLabel(periodLabel);

        // Stream operations
        long totalCount = transactions.size();
        summary.setTotalTransactions(totalCount);

        // 1. Deposits Sum & Count
        long depositCount = transactions.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.DEPOSIT)
                .count();
        BigDecimal totalDeposits = transactions.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.DEPOSIT)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_EVEN);
        summary.setDepositCount(depositCount);
        summary.setTotalDeposits(totalDeposits);

        // 2. Withdrawals Sum & Count
        long withdrawalCount = transactions.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.WITHDRAWAL)
                .count();
        BigDecimal totalWithdrawals = transactions.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.WITHDRAWAL)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_EVEN);
        summary.setWithdrawalCount(withdrawalCount);
        summary.setTotalWithdrawals(totalWithdrawals);

        // 3. Transfers Sent Sum & Count
        long transferSentCount = transactions.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_SENT)
                .count();
        BigDecimal transfersSent = transactions.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_SENT)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_EVEN);
        summary.setTransferSentCount(transferSentCount);
        summary.setTransfersSent(transfersSent);

        // 4. Transfers Received Sum & Count
        long transferReceivedCount = transactions.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_RECEIVED)
                .count();
        BigDecimal transfersReceived = transactions.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_RECEIVED)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_EVEN);
        summary.setTransferReceivedCount(transferReceivedCount);
        summary.setTransfersReceived(transfersReceived);

        // 5. Net Flow = (Deposits + Received) - (Withdrawals + Sent)
        BigDecimal totalInflow = totalDeposits.add(transfersReceived);
        BigDecimal totalOutflow = totalWithdrawals.add(transfersSent);
        BigDecimal netFlow = totalInflow.subtract(totalOutflow).setScale(2, RoundingMode.HALF_EVEN);
        summary.setNetFlow(netFlow);

        return summary;
    }

    /**
     * Calculates monthly breakdown for Chart 1 (Deposits vs Withdrawals) and Chart 2 (Monthly Activity).
     * Demonstrates: Collectors.groupingBy, chronological sequencing, and Map transformations.
     */
    public List<MonthlyTransactionSummary> getMonthlySummaries(Long accountId, LocalDate startDate, LocalDate endDate)
            throws SQLException {

        LocalDateTime startDt = startDate.atStartOfDay();
        LocalDateTime endDt = endDate.atTime(LocalTime.MAX);

        List<Transaction> transactions = analyticsRepository.findCompletedByAccountAndDateRange(accountId, startDt, endDt);

        // Group transactions by YearMonth using Stream API
        Map<YearMonth, List<Transaction>> grouped = transactions.stream()
                .filter(tx -> tx.getCreatedAt() != null)
                .collect(Collectors.groupingBy(tx -> YearMonth.from(tx.getCreatedAt())));

        // Build continuous sequence of months between start and end
        YearMonth startYm = YearMonth.from(startDate);
        YearMonth endYm = YearMonth.from(endDate);

        List<MonthlyTransactionSummary> result = new ArrayList<>();
        YearMonth current = startYm;

        while (!current.isAfter(endYm)) {
            List<Transaction> monthTxList = grouped.getOrDefault(current, Collections.emptyList());

            BigDecimal dep = monthTxList.stream()
                    .filter(tx -> tx.getTransactionType() == TransactionType.DEPOSIT)
                    .map(Transaction::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_EVEN);

            BigDecimal wth = monthTxList.stream()
                    .filter(tx -> tx.getTransactionType() == TransactionType.WITHDRAWAL)
                    .map(Transaction::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_EVEN);

            BigDecimal tSent = monthTxList.stream()
                    .filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_SENT)
                    .map(Transaction::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_EVEN);

            BigDecimal tRec = monthTxList.stream()
                    .filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_RECEIVED)
                    .map(Transaction::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_EVEN);

            long count = monthTxList.size();

            result.add(new MonthlyTransactionSummary(
                    current.toString(),
                    current.format(MONTH_LABEL_FMT),
                    dep,
                    wth,
                    tSent,
                    tRec,
                    count
            ));

            current = current.plusMonths(1);
        }

        return result;
    }

    /**
     * Calculates transaction category breakdown for Chart 3 (Doughnut).
     * Demonstrates: Stream filter, count, percentage calculation, and empty state support.
     */
    public List<TransactionCategorySummary> getCategoryBreakdown(Long accountId, LocalDate startDate, LocalDate endDate)
            throws SQLException {

        LocalDateTime startDt = startDate.atStartOfDay();
        LocalDateTime endDt = endDate.atTime(LocalTime.MAX);

        List<Transaction> transactions = analyticsRepository.findCompletedByAccountAndDateRange(accountId, startDt, endDt);
        long totalCompleted = transactions.size();

        // 1. Deposits
        long depCount = transactions.stream().filter(tx -> tx.getTransactionType() == TransactionType.DEPOSIT).count();
        BigDecimal depAmount = transactions.stream().filter(tx -> tx.getTransactionType() == TransactionType.DEPOSIT)
                .map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_EVEN);

        // 2. Withdrawals
        long wthCount = transactions.stream().filter(tx -> tx.getTransactionType() == TransactionType.WITHDRAWAL).count();
        BigDecimal wthAmount = transactions.stream().filter(tx -> tx.getTransactionType() == TransactionType.WITHDRAWAL)
                .map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_EVEN);

        // 3. Transfers Sent
        long sentCount = transactions.stream().filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_SENT).count();
        BigDecimal sentAmount = transactions.stream().filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_SENT)
                .map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_EVEN);

        // 4. Transfers Received
        long recCount = transactions.stream().filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_RECEIVED).count();
        BigDecimal recAmount = transactions.stream().filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_RECEIVED)
                .map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_EVEN);

        List<TransactionCategorySummary> list = new ArrayList<>();
        list.add(new TransactionCategorySummary(
                "DEPOSIT", "Deposits", depCount, depAmount,
                totalCompleted > 0 ? (depCount * 100.0 / totalCompleted) : 0.0
        ));
        list.add(new TransactionCategorySummary(
                "WITHDRAWAL", "Withdrawals", wthCount, wthAmount,
                totalCompleted > 0 ? (wthCount * 100.0 / totalCompleted) : 0.0
        ));
        list.add(new TransactionCategorySummary(
                "TRANSFER_SENT", "Transfers Sent", sentCount, sentAmount,
                totalCompleted > 0 ? (sentCount * 100.0 / totalCompleted) : 0.0
        ));
        list.add(new TransactionCategorySummary(
                "TRANSFER_RECEIVED", "Transfers Received", recCount, recAmount,
                totalCompleted > 0 ? (recCount * 100.0 / totalCompleted) : 0.0
        ));

        return list;
    }

    /**
     * Reconstructs chronological balance trend points for Chart 4.
     * Extracts reliable balance_after records from persistent ledger entries.
     * Demonstrates: Time-series modeling and financial ledger reconstruction.
     */
    public List<BalanceTrendPoint> getBalanceTrend(Long accountId, LocalDate startDate, LocalDate endDate)
            throws SQLException, AtmException {

        BankAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Account record not found."));

        LocalDateTime startDt = startDate.atStartOfDay();
        LocalDateTime endDt = endDate.atTime(LocalTime.MAX);

        List<Transaction> windowTx = analyticsRepository.findCompletedByAccountAndDateRange(accountId, startDt, endDt);

        List<BalanceTrendPoint> points = new ArrayList<>();

        // Check if there was an opening balance prior to startDt
        Optional<BigDecimal> priorBalanceOpt = analyticsRepository.findBalanceBefore(accountId, startDt);
        BigDecimal openingBalance = priorBalanceOpt.orElse(null);

        // If no transactions within window
        if (windowTx.isEmpty()) {
            BigDecimal bal = (openingBalance != null) ? openingBalance : account.getBalance();
            points.add(new BalanceTrendPoint(
                    null, startDt, startDate.format(DATE_LABEL_FMT), bal, BigDecimal.ZERO, "BALANCE", "Current Balance"
            ));
            points.add(new BalanceTrendPoint(
                    null, endDt, endDate.format(DATE_LABEL_FMT), bal, BigDecimal.ZERO, "BALANCE", "Current Balance"
            ));
            return points;
        }

        // If an opening balance is known, insert opening anchor point
        if (openingBalance != null) {
            points.add(new BalanceTrendPoint(
                    null, startDt, startDate.format(DATE_LABEL_FMT) + " (Opening)",
                    openingBalance, BigDecimal.ZERO, "OPENING", "Opening Balance"
            ));
        }

        // Add each completed transaction's resulting balance point chronologically
        for (Transaction tx : windowTx) {
            String label = tx.getCreatedAt().format(DATE_TIME_LABEL_FMT);
            String desc = switch (tx.getTransactionType()) {
                case DEPOSIT -> "Deposit (+" + formatCurrencyPlain(tx.getAmount()) + ")";
                case WITHDRAWAL -> "Withdrawal (-" + formatCurrencyPlain(tx.getAmount()) + ")";
                case TRANSFER_SENT -> "Transfer Sent (-" + formatCurrencyPlain(tx.getAmount()) + ")";
                case TRANSFER_RECEIVED -> "Transfer Received (+" + formatCurrencyPlain(tx.getAmount()) + ")";
                default -> tx.getTransactionType().name();
            };

            points.add(new BalanceTrendPoint(
                    tx.getTransactionId(),
                    tx.getCreatedAt(),
                    label,
                    tx.getBalanceAfter(),
                    tx.getAmount(),
                    tx.getTransactionType().name(),
                    desc
            ));
        }

        return points;
    }

    /**
     * Calculates daily frequency and activity volume for Chart 5.
     * Demonstrates: Chronological date walking, Stream filtering, and count aggregation.
     */
    public List<DailyFrequencyPoint> getTransactionFrequency(Long accountId, LocalDate startDate, LocalDate endDate)
            throws SQLException {

        LocalDateTime startDt = startDate.atStartOfDay();
        LocalDateTime endDt = endDate.atTime(LocalTime.MAX);

        List<Transaction> transactions = analyticsRepository.findCompletedByAccountAndDateRange(accountId, startDt, endDt);

        // Group by LocalDate
        Map<LocalDate, List<Transaction>> groupedByDay = transactions.stream()
                .filter(tx -> tx.getCreatedAt() != null)
                .collect(Collectors.groupingBy(tx -> tx.getCreatedAt().toLocalDate()));

        long daysBetween = ChronoUnit.DAYS.between(startDate, endDate);
        List<DailyFrequencyPoint> points = new ArrayList<>();

        if (daysBetween <= 62) {
            // Day-by-day continuous points
            LocalDate cur = startDate;
            while (!cur.isAfter(endDate)) {
                List<Transaction> dayTx = groupedByDay.getOrDefault(cur, Collections.emptyList());

                long dep = dayTx.stream().filter(t -> t.getTransactionType() == TransactionType.DEPOSIT).count();
                long wth = dayTx.stream().filter(t -> t.getTransactionType() == TransactionType.WITHDRAWAL).count();
                long trf = dayTx.stream().filter(t -> t.getTransactionType() == TransactionType.TRANSFER_SENT || t.getTransactionType() == TransactionType.TRANSFER_RECEIVED).count();

                BigDecimal vol = dayTx.stream().map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_EVEN);

                points.add(new DailyFrequencyPoint(
                        cur,
                        cur.format(DATE_LABEL_FMT),
                        dayTx.size(),
                        dep,
                        wth,
                        trf,
                        vol
                ));
                cur = cur.plusDays(1);
            }
        } else {
            // Group by week or month to avoid chart overcrowding
            YearMonth curYm = YearMonth.from(startDate);
            YearMonth endYm = YearMonth.from(endDate);

            while (!curYm.isAfter(endYm)) {
                final YearMonth thisYm = curYm;
                List<Transaction> ymTx = transactions.stream()
                        .filter(t -> t.getCreatedAt() != null && YearMonth.from(t.getCreatedAt()).equals(thisYm))
                        .collect(Collectors.toList());

                long dep = ymTx.stream().filter(t -> t.getTransactionType() == TransactionType.DEPOSIT).count();
                long wth = ymTx.stream().filter(t -> t.getTransactionType() == TransactionType.WITHDRAWAL).count();
                long trf = ymTx.stream().filter(t -> t.getTransactionType() == TransactionType.TRANSFER_SENT || t.getTransactionType() == TransactionType.TRANSFER_RECEIVED).count();

                BigDecimal vol = ymTx.stream().map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_EVEN);

                LocalDate repDate = curYm.atDay(1);
                points.add(new DailyFrequencyPoint(
                        repDate,
                        curYm.format(MONTH_LABEL_FMT),
                        ymTx.size(),
                        dep,
                        wth,
                        trf,
                        vol
                ));

                curYm = curYm.plusMonths(1);
            }
        }

        return points;
    }

    /**
     * Retrieves recent transactions for table preview within selected period.
     */
    public List<Map<String, Object>> getRecentActivity(Long accountId, LocalDate startDate, LocalDate endDate, int limit)
            throws SQLException {

        LocalDateTime startDt = startDate.atStartOfDay();
        LocalDateTime endDt = endDate.atTime(LocalTime.MAX);

        List<Transaction> transactions = analyticsRepository.findCompletedByAccountAndDateRange(accountId, startDt, endDt);

        // Sort descending by created_at
        return transactions.stream()
                .sorted(Comparator.comparing(Transaction::getCreatedAt).reversed())
                .limit(limit)
                .map(tx -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("transactionId", tx.getTransactionId());
                    map.put("date", tx.getCreatedAt().format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm")));
                    map.put("type", tx.getTransactionType().name());
                    map.put("amount", tx.getAmount());
                    map.put("balanceAfter", tx.getBalanceAfter());
                    map.put("status", tx.getStatus().name());
                    map.put("reference", "TX-" + String.format("%06d", tx.getTransactionId()));
                    return map;
                })
                .collect(Collectors.toList());
    }

    /**
     * All-in-one aggregation delivering summary cards, all 5 charts, and recent activity
     * in a single coordinated, optimized payload.
     */
    public Map<String, Object> getOverview(Long accountId, String preset, String customStart, String customEnd)
            throws SQLException, AtmException {

        LocalDate[] dates = resolveDateRange(preset, customStart, customEnd);
        LocalDate start = dates[0];
        LocalDate end = dates[1];
        String periodLabel = resolvePeriodLabel(preset, start, end);

        AnalyticsSummary summary = getSummary(accountId, start, end, periodLabel);
        List<MonthlyTransactionSummary> monthly = getMonthlySummaries(accountId, start, end);
        List<TransactionCategorySummary> distribution = getCategoryBreakdown(accountId, start, end);
        List<BalanceTrendPoint> balanceTrend = getBalanceTrend(accountId, start, end);
        List<DailyFrequencyPoint> frequency = getTransactionFrequency(accountId, start, end);
        List<Map<String, Object>> recentActivity = getRecentActivity(accountId, start, end, 10);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("summary", summary);
        response.put("monthly", monthly);
        response.put("distribution", distribution);
        response.put("balanceTrend", balanceTrend);
        response.put("frequency", frequency);
        response.put("recentActivity", recentActivity);
        response.put("hasActivity", summary.getTotalTransactions() > 0);

        return response;
    }

    /**
     * Generates downloadable CSV content summarizing the selected analytics period.
     */
    public String generateCsvReport(Long accountId, String preset, String customStart, String customEnd)
            throws SQLException, AtmException {

        LocalDate[] dates = resolveDateRange(preset, customStart, customEnd);
        LocalDate start = dates[0];
        LocalDate end = dates[1];
        String periodLabel = resolvePeriodLabel(preset, start, end);

        AnalyticsSummary summary = getSummary(accountId, start, end, periodLabel);
        LocalDateTime startDt = start.atStartOfDay();
        LocalDateTime endDt = end.atTime(LocalTime.MAX);
        List<Transaction> transactions = analyticsRepository.findCompletedByAccountAndDateRange(accountId, startDt, endDt);

        StringBuilder sb = new StringBuilder();
        sb.append("======================================================================\n");
        sb.append("VAULTX ATM SIMULATION SYSTEM - TRANSACTION ANALYTICS REPORT\n");
        sb.append("======================================================================\n");
        sb.append("Generated On,").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append("\n");
        sb.append("Account Number,").append(summary.getAccountNumber()).append("\n");
        sb.append("Account Holder,").append(summary.getHolderName()).append("\n");
        sb.append("Report Period,").append(summary.getPeriodLabel()).append(" (").append(start).append(" to ").append(end).append(")\n");
        sb.append("Current Ledger Balance,₹").append(summary.getCurrentBalance().toPlainString()).append("\n");
        sb.append("\n");

        sb.append("--- FINANCIAL SUMMARY ---\n");
        sb.append("Metric,Amount (INR),Transaction Count\n");
        sb.append("Total Deposits,₹").append(summary.getTotalDeposits().toPlainString()).append(",").append(summary.getDepositCount()).append("\n");
        sb.append("Total Withdrawals,₹").append(summary.getTotalWithdrawals().toPlainString()).append(",").append(summary.getWithdrawalCount()).append("\n");
        sb.append("Transfers Sent,₹").append(summary.getTransfersSent().toPlainString()).append(",").append(summary.getTransferSentCount()).append("\n");
        sb.append("Transfers Received,₹").append(summary.getTransfersReceived().toPlainString()).append(",").append(summary.getTransferReceivedCount()).append("\n");
        sb.append("Net Financial Flow,₹").append(summary.getNetFlow().toPlainString()).append(",-\n");
        sb.append("Total Completed Transactions,-,").append(summary.getTotalTransactions()).append("\n");
        sb.append("\n");

        sb.append("--- DETAILED TRANSACTION LEDGER ---\n");
        sb.append("Reference Number,Date & Time,Transaction Type,Amount (INR),Resulting Balance (INR),Status\n");

        for (Transaction tx : transactions) {
            String ref = "TX-" + String.format("%06d", tx.getTransactionId());
            String dt = tx.getCreatedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            String prefix = (tx.getTransactionType() == TransactionType.DEPOSIT || tx.getTransactionType() == TransactionType.TRANSFER_RECEIVED) ? "+" : "-";

            sb.append(ref).append(",")
              .append(dt).append(",")
              .append(tx.getTransactionType().name()).append(",")
              .append(prefix).append("₹").append(tx.getAmount().toPlainString()).append(",")
              .append("₹").append(tx.getBalanceAfter().toPlainString()).append(",")
              .append(tx.getStatus().name()).append("\n");
        }

        return sb.toString();
    }

    private String formatCurrencyPlain(BigDecimal amount) {
        return "₹" + ((amount != null) ? amount.setScale(2, RoundingMode.HALF_EVEN).toPlainString() : "0.00");
    }
}

