package com.atm.service;

import com.atm.database.DatabaseConnection;
import com.atm.exception.AccountNotFoundException;
import com.atm.exception.AtmException;
import com.atm.exception.InsufficientBalanceException;
import com.atm.exception.InvalidAmountException;
import com.atm.exception.InvalidPinException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.BankAccount;
import com.atm.model.DepositTransaction;
import com.atm.model.Transaction;
import com.atm.model.TransactionType;
import com.atm.model.WithdrawalTransaction;
import com.atm.repository.AccountRepository;
import com.atm.repository.TransactionRepository;
import com.atm.util.SessionManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * ATM Core Banking Service executing atomic, thread-safe financial operations.
 * Demonstrates: Concurrency Safety, Synchronized Execution, JDBC Transactions (commit & rollback),
 * BigDecimal monetary operations, Custom Exception Handling, PIN Authorization, and Post-Commit SMS Alerts.
 */
public class ATMService {

    private static final Logger LOGGER = Logger.getLogger(ATMService.class.getName());
    private static final int MAX_IDEMPOTENCY_ENTRIES = 2000;

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final SmsService smsService;
    private final AtmPinSecurityService atmPinSecurityService;

    // Monitor locks per account ID to guarantee concurrent operation safety without global bottleneck
    private static final Map<Long, Object> accountLocks = new ConcurrentHashMap<>();

    // Bounded per-operation idempotency store preventing duplicate deposit/withdrawal submissions
    private static final Map<String, Transaction> idempotencyStore = Collections.synchronizedMap(
            new LinkedHashMap<String, Transaction>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Transaction> eldest) {
                    return size() > MAX_IDEMPOTENCY_ENTRIES;
                }
            }
    );

    public ATMService() {
        this(new AccountRepository(), new TransactionRepository(), new SmsService(), new AtmPinSecurityService());
    }

    public ATMService(AccountRepository accountRepository, TransactionRepository transactionRepository) {
        this(accountRepository, transactionRepository, new SmsService(), new AtmPinSecurityService());
    }

    public ATMService(AccountRepository accountRepository, TransactionRepository transactionRepository, SmsService smsService) {
        this(accountRepository, transactionRepository, smsService, new AtmPinSecurityService());
    }

    public ATMService(AccountRepository accountRepository,
                      TransactionRepository transactionRepository,
                      SmsService smsService,
                      AtmPinSecurityService atmPinSecurityService) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.smsService = smsService;
        this.atmPinSecurityService = atmPinSecurityService;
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
     * PIN-verified, session-authenticated, idempotent deposit operation.
     */
    public Transaction deposit(SessionManager.Session session,
                               Long accountId,
                               BigDecimal amount,
                               String rawPin,
                               String idempotencyKey,
                               String deviceInfo)
            throws AtmException, SQLException {

        validateSessionAndPinFormat(session, accountId, rawPin, "deposit");
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Deposit amount must be strictly greater than zero.");
        }

        BigDecimal scaledAmount = amount.setScale(2, RoundingMode.HALF_EVEN);
        String cacheKey = buildIdempotencyCacheKey(accountId, "DEPOSIT", idempotencyKey);

        synchronized (getAccountLock(accountId)) {
            BankAccount account = accountRepository.findById(accountId)
                    .orElseThrow(() -> new AccountNotFoundException("Account ID " + accountId + " does not exist."));

            atmPinSecurityService.verifyPinForSession(session, account, rawPin, "Cash Deposit", deviceInfo);

            if (cacheKey != null) {
                Transaction existing = idempotencyStore.get(cacheKey);
                if (existing != null) {
                    return existing;
                }
            }

            Transaction savedTx = executeDepositInternal(accountId, scaledAmount);
            if (cacheKey != null && savedTx != null) {
                idempotencyStore.put(cacheKey, savedTx);
            }
            return savedTx;
        }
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

        synchronized (getAccountLock(accountId)) {
            return executeDepositInternal(accountId, scaledAmount);
        }
    }

    private Transaction executeDepositInternal(Long accountId, BigDecimal scaledAmount)
            throws AccountNotFoundException, SQLException {
        Connection conn = null;
        try {
            conn = DatabaseConnection.getConnection();
            conn.setAutoCommit(false);

            Optional<BankAccount> accountOpt = accountRepository.findById(accountId);
            if (accountOpt.isEmpty()) {
                throw new AccountNotFoundException("Account ID " + accountId + " does not exist.");
            }

            BankAccount account = accountOpt.get();

            DepositTransaction depositTx = new DepositTransaction(accountId, scaledAmount, BigDecimal.ZERO);
            BigDecimal newBalance = depositTx.applyToBalance(account.getBalance());
            depositTx.setBalanceAfter(newBalance);

            accountRepository.updateBalanceWithConnection(conn, accountId, newBalance);
            Transaction savedTx = transactionRepository.saveWithConnection(conn, depositTx);

            conn.commit();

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
                    conn.rollback();
                } catch (Exception ignored) {
                }
            }
            throw ex;
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException ignored) {
                }
            }
        }
    }

    /**
     * PIN-verified, session-authenticated, idempotent withdrawal operation.
     */
    public Transaction withdraw(SessionManager.Session session,
                                Long accountId,
                                BigDecimal amount,
                                String rawPin,
                                String idempotencyKey,
                                String deviceInfo)
            throws AtmException, SQLException {

        validateSessionAndPinFormat(session, accountId, rawPin, "withdrawal");
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Withdrawal amount must be strictly greater than zero.");
        }

        BigDecimal scaledAmount = amount.setScale(2, RoundingMode.HALF_EVEN);
        String cacheKey = buildIdempotencyCacheKey(accountId, "WITHDRAWAL", idempotencyKey);

        synchronized (getAccountLock(accountId)) {
            BankAccount account = accountRepository.findById(accountId)
                    .orElseThrow(() -> new AccountNotFoundException("Account ID " + accountId + " does not exist."));

            atmPinSecurityService.verifyPinForSession(session, account, rawPin, "Cash Withdrawal", deviceInfo);

            if (cacheKey != null) {
                Transaction existing = idempotencyStore.get(cacheKey);
                if (existing != null) {
                    return existing;
                }
            }

            Transaction savedTx = executeWithdrawInternal(accountId, scaledAmount);
            if (cacheKey != null && savedTx != null) {
                idempotencyStore.put(cacheKey, savedTx);
            }
            return savedTx;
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

        synchronized (getAccountLock(accountId)) {
            return executeWithdrawInternal(accountId, scaledAmount);
        }
    }

    private Transaction executeWithdrawInternal(Long accountId, BigDecimal scaledAmount)
            throws InsufficientBalanceException, AccountNotFoundException, SQLException {
        Connection conn = null;
        try {
            conn = DatabaseConnection.getConnection();
            conn.setAutoCommit(false);

            Optional<BankAccount> accountOpt = accountRepository.findById(accountId);
            if (accountOpt.isEmpty()) {
                throw new AccountNotFoundException("Account ID " + accountId + " does not exist.");
            }

            BankAccount account = accountOpt.get();

            if (!account.canWithdraw(scaledAmount)) {
                throw new InsufficientBalanceException(
                        "Insufficient balance! Available: ₹" + account.getBalance() + ", Requested: ₹" + scaledAmount);
            }

            WithdrawalTransaction withdrawTx = new WithdrawalTransaction(accountId, scaledAmount, BigDecimal.ZERO);
            BigDecimal newBalance = withdrawTx.applyToBalance(account.getBalance());
            withdrawTx.setBalanceAfter(newBalance);

            accountRepository.updateBalanceWithConnection(conn, accountId, newBalance);
            Transaction savedTx = transactionRepository.saveWithConnection(conn, withdrawTx);

            conn.commit();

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
                    conn.rollback();
                } catch (Exception ignored) {
                }
            }
            throw ex;
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException ignored) {
                }
            }
        }
    }

    private void validateSessionAndPinFormat(SessionManager.Session session, Long accountId, String rawPin, String operationLabel)
            throws AtmException {
        if (session == null || session.getSessionId() == null || SessionManager.getSession(session.getSessionId()).isEmpty()) {
            throw new UnauthorizedException("Session expired or invalid. Please login again.");
        }
        if (accountId == null || (session.getAccountId() != null && !session.getAccountId().equals(accountId))) {
            throw new UnauthorizedException("Unauthorized account access for active session.");
        }
        if (rawPin == null || !rawPin.trim().matches("^\\d{4}$")) {
            throw new AtmException("Please enter a valid 4-digit ATM PIN to authorize this " + operationLabel + ".", 400);
        }
    }

    private String buildIdempotencyCacheKey(Long accountId, String type, String idempotencyKey) {
        if (accountId == null || idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
            return null;
        }
        return accountId + ":" + type + ":" + idempotencyKey.trim();
    }
}
