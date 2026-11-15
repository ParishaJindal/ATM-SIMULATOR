package com.atm.service;

import com.atm.model.Transaction;
import com.atm.model.TransactionType;
import com.atm.repository.TransactionRepository;
import com.atm.util.CsvExporter;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Service managing transaction logs, Stream API analytics, and CSV exports.
 * Demonstrates: Java 8+ Stream API (filter, map, sorted, count, reduce, collect),
 * Method References, Lambda Expressions, Custom Comparators, and File Generation.
 */
public class TransactionService {

    private final TransactionRepository transactionRepository;

    public TransactionService() {
        this.transactionRepository = new TransactionRepository();
    }

    public TransactionService(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    /**
     * Retrieves all transactions for an account, sorted by date descending.
     * Demonstrates: Stream API sorted() with Comparator.
     */
    public List<Transaction> getTransactionsForAccount(Long accountId) throws SQLException {
        List<Transaction> list = transactionRepository.findByAccountId(accountId);
        return list.stream()
                .sorted(Comparator.comparing(Transaction::getCreatedAt).reversed())
                .collect(Collectors.toList());
    }

    /**
     * Filters transactions by type using Stream API filter().
     * Demonstrates: Lambda Predicate and Stream API filtering.
     */
    public List<Transaction> filterByType(Long accountId, TransactionType type) throws SQLException {
        List<Transaction> list = transactionRepository.findByAccountId(accountId);
        if (type == null) {
            return list;
        }
        if (type == TransactionType.TRANSFER) {
            return list.stream()
                    .filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER
                            || tx.getTransactionType() == TransactionType.TRANSFER_SENT
                            || tx.getTransactionType() == TransactionType.TRANSFER_RECEIVED)
                    .sorted(Comparator.comparing(Transaction::getCreatedAt).reversed())
                    .collect(Collectors.toList());
        }
        return list.stream()
                .filter(tx -> tx.getTransactionType() == type)
                .sorted(Comparator.comparing(Transaction::getCreatedAt).reversed())
                .collect(Collectors.toList());
    }

    /**
     * Computes comprehensive financial analytics and summary metrics using Stream API.
     * Demonstrates: Stream filter(), map(), reduce(), count(), and BigDecimal aggregation.
     */
    public Map<String, Object> getTransactionSummary(Long accountId) throws SQLException {
        List<Transaction> list = transactionRepository.findByAccountId(accountId);

        // Stream count()
        long totalCount = list.size();

        // Stream filter() + count() for deposits
        long depositCount = list.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.DEPOSIT)
                .count();

        // Stream filter() + count() for withdrawals
        long withdrawalCount = list.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.WITHDRAWAL)
                .count();

        // Stream filter() + map() + reduce() for total deposited sum
        BigDecimal totalDeposits = list.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.DEPOSIT)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_EVEN);

        // Stream filter() + map() + reduce() for total withdrawn sum
        BigDecimal totalWithdrawals = list.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.WITHDRAWAL)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_EVEN);

        // Stream analytics for peer-to-peer transfers
        long transferSentCount = list.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_SENT)
                .count();

        long transferReceivedCount = list.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_RECEIVED)
                .count();

        BigDecimal totalTransferredOut = list.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_SENT)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_EVEN);

        BigDecimal totalTransferredIn = list.stream()
                .filter(tx -> tx.getTransactionType() == TransactionType.TRANSFER_RECEIVED)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_EVEN);

        // Net balance flow: (Deposits + Received) - (Withdrawals + Sent)
        BigDecimal totalInflow = totalDeposits.add(totalTransferredIn).setScale(2, RoundingMode.HALF_EVEN);
        BigDecimal totalOutflow = totalWithdrawals.add(totalTransferredOut).setScale(2, RoundingMode.HALF_EVEN);
        BigDecimal netFlow = totalInflow.subtract(totalOutflow).setScale(2, RoundingMode.HALF_EVEN);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalTransactions", totalCount);
        summary.put("depositCount", depositCount);
        summary.put("withdrawalCount", withdrawalCount);
        summary.put("transferSentCount", transferSentCount);
        summary.put("transferReceivedCount", transferReceivedCount);
        summary.put("totalDeposits", totalDeposits);
        summary.put("totalWithdrawals", totalWithdrawals);
        summary.put("totalTransferredOut", totalTransferredOut);
        summary.put("totalTransferredIn", totalTransferredIn);
        summary.put("netFlow", netFlow);

        return summary;
    }

    /**
     * Exports transactions for an account to a CSV document.
     * Demonstrates: Java File I/O, try-with-resources, and Generics.
     */
    public String exportToCsv(Long accountId) throws SQLException, IOException {
        List<Transaction> transactions = getTransactionsForAccount(accountId);
        return CsvExporter.exportTransactionsToCsv(transactions);
    }
}

