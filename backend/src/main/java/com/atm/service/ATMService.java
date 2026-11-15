package com.atm.service;

import com.atm.database.DatabaseConnection;
import com.atm.exception.AccountNotFoundException;
import com.atm.exception.InsufficientBalanceException;
import com.atm.exception.InvalidAmountException;
import com.atm.model.BankAccount;
import com.atm.model.DepositTransaction;
import com.atm.model.Transaction;
import com.atm.model.TransactionType;
import com.atm.model.WithdrawalTransaction;
import com.atm.repository.AccountRepository;
import com.atm.repository.TransactionRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * ATM Core Banking Service executing atomic, thread-safe financial operations.
 * Demonstrates: Concurrency Safety, Synchronized Execution, JDBC Transactions (commit & rollback),
 * BigDecimal monetary operations, Custom Exception Handling, and Post-Commit SMS Transaction Alerts.
 */
public class ATMService {

    private static final Logger LOGGER = Logger.getLogger(ATMService.class.getName());

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final SmsService smsService;

    // Monitor locks per account ID to guarantee concurrent operation safety without global bottleneck
    private static final Map<Long, Object> accountLocks = new ConcurrentHashMap<>();

    public ATMService() {
        this(new AccountRepository(), new TransactionRepository(), new SmsService());
    }

    public ATMService(AccountRepository accountRepository, TransactionRepository transactionRepository) {
        this(accountRepository, transactionRepository, new SmsService());
    }

    public ATMService(AccountRepository accountRepository, TransactionRepository transactionRepository, SmsService smsService) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.smsService = smsService;
    }

    private Object getAccountLock(Long accountId) {
        return accountLocks.computeIfAbsent(accountId, k -> new Object());
    }

    /**
     * Checks and retrieves the current account balance.
     */
    public BigDecimal checkBalance(Long accountId) throws AccountNotFoundException, SQLException {
        Optional<BankAccount> accountOpt = accountRepository.findById(accountId);
        if (accountOpt.isEmpty()) {
            throw new AccountNotFoundException("Account ID " + accountId + " not found.");
        }
        return accountOpt.get().getBalance();
    }

    /**
     * Retrieves full account information for dashboard display.
     */
    public BankAccount getAccountDetails(Long accountId) throws AccountNotFoundException, SQLException {
        Optional<BankAccount> accountOpt = accountRepository.findById(accountId);
        if (accountOpt.isEmpty()) {
            throw new AccountNotFoundException("Account ID " + accountId + " not found.");
        }
        return accountOpt.get();
    }

    /**
     * Atomically deposits funds into an account within a database transaction.
     * Demonstrates: synchronized block, Connection.setAutoCommit(false), commit(), rollback(), try-with-resources.
     * Sends post-commit SMS transaction alert without endangering committed transaction.
     */
    public Transaction deposit(Long accountId, BigDecimal amount)
            throws InvalidAmountException, AccountNotFoundException, SQLException {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Deposit amount must be strictly greater than zero.");
        }

        BigDecimal scaledAmount = amount.setScale(2, RoundingMode.HALF_EVEN);

        // Thread-safe synchronization on the specific account lock
        synchronized (getAccountLock(accountId)) {
            Connection conn = null;
            try {
                conn = DatabaseConnection.getConnection();
                // Begin atomic transaction
                conn.setAutoCommit(false);

                Optional<BankAccount> accountOpt = accountRepository.findById(accountId);
                if (accountOpt.isEmpty()) {
                    throw new AccountNotFoundException("Account ID " + accountId + " does not exist.");
                }

                BankAccount account = accountOpt.get();

                // Compute updated balance using polymorphic model method
                DepositTransaction depositTx = new DepositTransaction(accountId, scaledAmount, BigDecimal.ZERO);
                BigDecimal newBalance = depositTx.applyToBalance(account.getBalance());
                depositTx.setBalanceAfter(newBalance);

                // Update database balance
                accountRepository.updateBalanceWithConnection(conn, accountId, newBalance);

                // Record audit transaction
                Transaction savedTx = transactionRepository.saveWithConnection(conn, depositTx);

                // Commit transaction
                conn.commit();

                // Trigger SMS Alert only after database transaction has committed successfully
                if (smsService != null) {
                    try {
                        smsService.sendTransactionAlert(
                                account.getUserId(),
                                account.getAccountNumber(),
                                scaledAmount,
                                newBalance,
                                TransactionType.DEPOSIT,
                                savedTx.getReferenceNumber()
                        );
                    } catch (Exception smsEx) {
                        LOGGER.log(Level.WARNING, "Failed to dispatch post-commit deposit SMS alert: " + smsEx.getMessage());
                    }
                }

                return savedTx;

            } catch (SQLException | AccountNotFoundException | RuntimeException ex) {
                if (conn != null) {
                    try {
                        conn.rollback(); // Rollback changes on any failure
                    } catch (Exception ignored) {
                        // Ignore rollback exceptions if no active transaction was begun
                    }
                }
                throw ex;
            } finally {
                if (conn != null) {
                    try {
                        conn.setAutoCommit(true);
                        conn.close();
                    } catch (SQLException closeEx) {
                        // ignore
                    }
                }
            }
        }
    }

    /**
     * Atomically withdraws funds from an account within a database transaction.
     * Validates that withdrawal does not exceed available balance.
     * Demonstrates: Race condition prevention, atomic commit/rollback.
     * Sends post-commit SMS transaction alert without endangering committed transaction.
     */
    public Transaction withdraw(Long accountId, BigDecimal amount)
            throws InvalidAmountException, InsufficientBalanceException, AccountNotFoundException, SQLException {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Withdrawal amount must be strictly greater than zero.");
        }

        BigDecimal scaledAmount = amount.setScale(2, RoundingMode.HALF_EVEN);

        // Synchronize on the specific account to prevent concurrent overdrafts
        synchronized (getAccountLock(accountId)) {
            Connection conn = null;
            try {
                conn = DatabaseConnection.getConnection();
                conn.setAutoCommit(false);

                Optional<BankAccount> accountOpt = accountRepository.findById(accountId);
                if (accountOpt.isEmpty()) {
                    throw new AccountNotFoundException("Account ID " + accountId + " does not exist.");
                }

                BankAccount account = accountOpt.get();

                // Check sufficient balance
                if (!account.canWithdraw(scaledAmount)) {
                    throw new InsufficientBalanceException(
                            "Insufficient balance! Available: ₹" + account.getBalance() + ", Requested: ₹" + scaledAmount);
                }

                // Compute updated balance using polymorphic model method
                WithdrawalTransaction withdrawTx = new WithdrawalTransaction(accountId, scaledAmount, BigDecimal.ZERO);
                BigDecimal newBalance = withdrawTx.applyToBalance(account.getBalance());
                withdrawTx.setBalanceAfter(newBalance);

                // Update database balance
                accountRepository.updateBalanceWithConnection(conn, accountId, newBalance);

                // Record audit transaction
                Transaction savedTx = transactionRepository.saveWithConnection(conn, withdrawTx);

                // Commit transaction
                conn.commit();

                // Trigger SMS Alert only after database transaction has committed successfully
                if (smsService != null) {
                    try {
                        smsService.sendTransactionAlert(
                                account.getUserId(),
                                account.getAccountNumber(),
                                scaledAmount,
                                newBalance,
                                TransactionType.WITHDRAWAL,
                                savedTx.getReferenceNumber()
                        );
                    } catch (Exception smsEx) {
                        LOGGER.log(Level.WARNING, "Failed to dispatch post-commit withdrawal SMS alert: " + smsEx.getMessage());
                    }
                }

                return savedTx;

            } catch (Exception ex) {
                if (conn != null) {
                    try {
                        conn.rollback(); // Rollback transaction on failure
                    } catch (Exception ignored) {
                        // Ignore rollback exceptions if no active transaction was begun
                    }
                }
                throw ex;
            } finally {
                if (conn != null) {
                    try {
                        conn.setAutoCommit(true);
                        conn.close();
                    } catch (SQLException closeEx) {
                        // ignore
                    }
                }
            }
        }
    }
}
