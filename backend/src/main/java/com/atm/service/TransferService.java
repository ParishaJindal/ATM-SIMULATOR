package com.atm.service;

import com.atm.database.DatabaseConnection;
import com.atm.exception.AccountLockedException;
import com.atm.exception.AccountNotFoundException;
import com.atm.exception.AtmException;
import com.atm.exception.InsufficientBalanceException;
import com.atm.exception.InvalidAmountException;
import com.atm.exception.InvalidPinException;
import com.atm.exception.InvalidRecipientException;
import com.atm.exception.TransferFailedException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.AccountStatus;
import com.atm.model.BankAccount;
import com.atm.model.TransactionType;
import com.atm.model.Transfer;
import com.atm.model.TransferReceipt;
import com.atm.model.TransferTransaction;
import com.atm.repository.AccountRepository;
import com.atm.repository.TransactionRepository;
import com.atm.repository.TransferRepository;
import com.atm.repository.UserRepository;
import com.atm.model.MobileOtp;
import com.atm.model.User;
import com.atm.util.PhoneValidator;
import com.atm.util.SessionManager;
import java.util.logging.Level;
import java.util.logging.Logger;
import com.atm.util.PasswordHasher;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service orchestrating peer-to-peer account transfers.
 * Demonstrates: ACID Transactions with JDBC commit/rollback, Deadlock Prevention by Resource Ordering,
 * Idempotency Key enforcement, Cryptographic PIN verification, and Sensitive Data Masking.
 */
public class TransferService {

    public static final BigDecimal MAX_TRANSFER_LIMIT = new BigDecimal("50000.00");
    private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final Logger LOGGER = Logger.getLogger(TransferService.class.getName());

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final TransferRepository transferRepository;
    private final UserRepository userRepository;
    private final SmsService smsService;
    private final MobileOtpService mobileOtpService;
    private final AtmPinSecurityService atmPinSecurityService;

    // Per-account monitor locks to guarantee thread-safety while preventing global bottlenecks
    private static final Map<Long, Object> accountLocks = new ConcurrentHashMap<>();

    public TransferService() {
        this(new AccountRepository(), new TransactionRepository(), new TransferRepository(),
                new UserRepository(), new SmsService(), new MobileOtpService(), new AtmPinSecurityService());
    }

    public TransferService(AccountRepository accountRepository,
                           TransactionRepository transactionRepository,
                           TransferRepository transferRepository) {
        this(accountRepository, transactionRepository, transferRepository,
                new UserRepository(), new SmsService(), new MobileOtpService(), new AtmPinSecurityService());
    }

    public TransferService(AccountRepository accountRepository,
                           TransactionRepository transactionRepository,
                           TransferRepository transferRepository,
                           UserRepository userRepository,
                           SmsService smsService,
                           MobileOtpService mobileOtpService) {
        this(accountRepository, transactionRepository, transferRepository,
                userRepository, smsService, mobileOtpService, new AtmPinSecurityService());
    }

    public TransferService(AccountRepository accountRepository,
                           TransactionRepository transactionRepository,
                           TransferRepository transferRepository,
                           UserRepository userRepository,
                           SmsService smsService,
                           MobileOtpService mobileOtpService,
                           AtmPinSecurityService atmPinSecurityService) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.transferRepository = transferRepository;
        this.userRepository = userRepository;
        this.smsService = smsService;
        this.mobileOtpService = mobileOtpService;
        this.atmPinSecurityService = atmPinSecurityService != null ? atmPinSecurityService : new AtmPinSecurityService();
    }

    private Object getAccountLock(Long accountId) {
        return accountLocks.computeIfAbsent(accountId, k -> new Object());
    }

    /**
     * Validates candidate recipient account and returns masked information for preview.
     */
    public Map<String, Object> validateRecipient(Long senderAccountId, String recipientAccountNumber)
            throws AtmException, SQLException {
        if (recipientAccountNumber == null || recipientAccountNumber.trim().isEmpty()) {
            throw new InvalidRecipientException("Recipient account number is required.");
        }

        String cleanedAcc = recipientAccountNumber.trim().replaceAll("\\s+", "");
        if (!cleanedAcc.matches("^\\d{12}$")) {
            throw new InvalidRecipientException("Invalid account format. Account number must be exactly 12 digits.");
        }

        Optional<BankAccount> recipientOpt = accountRepository.findByAccountNumber(cleanedAcc);
        if (recipientOpt.isEmpty()) {
            throw new InvalidRecipientException("Recipient account not found. Please verify the 12-digit number.");
        }

        BankAccount recipient = recipientOpt.get();

        if (senderAccountId != null && recipient.getAccountId().equals(senderAccountId)) {
            throw new InvalidRecipientException("Cannot transfer funds to your own account.");
        }

        if (recipient.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new InvalidRecipientException("Recipient account is currently " + recipient.getAccountStatus() + " and cannot receive funds.");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", true);
        result.put("recipientNameMasked", maskName(recipient.getHolderName()));
        result.put("recipientAccountMasked", maskAccountNumber(recipient.getAccountNumber()));
        result.put("recipientAccountNumber", recipient.getAccountNumber());
        return result;
    }

    /**
     * Executes atomic funds transfer between two accounts within a coordinated JDBC transaction.
     * Prevents deadlocks by sorting account lock acquisitions.
     */
    public Map<String, Object> requestTransferOtp(Long senderAccountId, Long senderUserId, BigDecimal amount)
            throws AtmException, SQLException {
        if (senderUserId == null && senderAccountId != null) {
            Optional<BankAccount> sOpt = accountRepository.findById(senderAccountId);
            if (sOpt.isPresent()) senderUserId = sOpt.get().getUserId();
        }
        if (senderUserId == null) {
            throw new AtmException("Sender user profile could not be resolved.");
        }
        User senderUser = userRepository.findById(senderUserId)
                .orElseThrow(() -> new AtmException("Sender user profile not found."));

        String phone = senderUser.getPhone();
        if (phone == null || !PhoneValidator.isValidIndianMobile(phone)) {
            throw new AtmException("No registered Indian mobile number linked to account. Please update mobile in settings.");
        }

        try {
            MobileOtp otpRecord = mobileOtpService.generateAndSendOtp(senderUserId, phone, MobileOtp.PURPOSE_TRANSFER_AUTH, null);
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("phoneMasked", senderUser.getMaskedPhone());
            res.put("expiresInSeconds", MobileOtp.EXPIRY_MINUTES * 60);
            res.put("cooldownSeconds", MobileOtp.RESEND_COOLDOWN_SECONDS);
            return res;
        } catch (AtmException e) {
            throw e;
        } catch (Exception e) {
            throw new AtmException("Failed to send transfer OTP: " + e.getMessage(), 500);
        }
    }

    public TransferReceipt executeTransfer(Long senderAccountId, String recipientAccountNumber, BigDecimal amount,
                                          String rawPin, String note, String idempotencyKey)
            throws AtmException, SQLException {
        return executeTransfer(null, senderAccountId, null, recipientAccountNumber, amount, rawPin, note, idempotencyKey, null, null);
    }

    public TransferReceipt executeTransfer(Long senderAccountId, Long senderUserId, String recipientAccountNumber,
                                          BigDecimal amount, String rawPin, String note, String idempotencyKey, String otp)
            throws AtmException, SQLException {
        return executeTransfer(null, senderAccountId, senderUserId, recipientAccountNumber, amount, rawPin, note, idempotencyKey, otp, null);
    }

    public TransferReceipt executeTransfer(SessionManager.Session session, Long senderAccountId, Long senderUserId,
                                          String recipientAccountNumber, BigDecimal amount, String rawPin,
                                          String note, String idempotencyKey, String otp, String deviceInfo)
            throws AtmException, SQLException {

        // 1. Check idempotency key if provided to prevent duplicate transfer execution
        if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
            Optional<Transfer> existingTransfer = transferRepository.findByIdempotencyKey(idempotencyKey.trim());
            if (existingTransfer.isPresent()) {
                Transfer existing = existingTransfer.get();
                Optional<BankAccount> senderOpt = accountRepository.findById(existing.getSenderAccountId());
                Optional<BankAccount> recipientOpt = accountRepository.findById(existing.getRecipientAccountId());
                if (senderOpt.isPresent() && recipientOpt.isPresent()) {
                    return buildReceipt(
                            existing.getReferenceNumber(),
                            existing.getCreatedAt(),
                            senderOpt.get(),
                            recipientOpt.get(),
                            existing.getAmount(),
                            existing.getTransferNote(),
                            senderOpt.get().getBalance()
                    );
                }
            }
        }

        // 2. Validate transfer amount
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Transfer amount must be strictly greater than zero.");
        }

        BigDecimal scaledAmount = amount.setScale(2, RoundingMode.HALF_EVEN);
        if (scaledAmount.compareTo(MAX_TRANSFER_LIMIT) > 0) {
            throw new InvalidAmountException("Transfer amount exceeds maximum simulation limit of ₹" + MAX_TRANSFER_LIMIT.toPlainString() + ".");
        }

        // 3. Validate PIN requirement
        if (rawPin == null || !rawPin.trim().matches("^\\d{4}$")) {
            throw new InvalidPinException("A valid 4-digit ATM PIN is required to authorize this transfer.");
        }

        // 4. Verify sender account and status
        Optional<BankAccount> senderOpt = accountRepository.findById(senderAccountId);
        if (senderOpt.isEmpty()) {
            throw new AccountNotFoundException("Sender account ID " + senderAccountId + " not found.");
        }
        BankAccount sender = senderOpt.get();

        if (sender.getAccountStatus() == AccountStatus.LOCKED) {
            throw new AccountLockedException("Your account is locked due to security limits. Please contact support.");
        } else if (sender.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new AccountLockedException("Your account is currently " + sender.getAccountStatus() + ".");
        }

        // Check optional SMS OTP requirement for transfers
        Long effectiveUserId = senderUserId != null ? senderUserId : sender.getUserId();
        if (effectiveUserId != null && userRepository != null) {
            Optional<User> uOpt = userRepository.findById(effectiveUserId);
            if (uOpt.isPresent() && uOpt.get().isSmsTransferOtpRequired()) {
                if (otp == null || otp.trim().isEmpty()) {
                    throw new AtmException("SMS OTP verification is required to authorize this transfer. Please enter the 6-digit code.", 400);
                }
                String phone = uOpt.get().getPhone();
                if (phone == null || !PhoneValidator.isValidIndianMobile(phone)) {
                    throw new AtmException("No verified mobile number configured for transfer OTP.", 400);
                }
                try {
                    mobileOtpService.verifyOtp(effectiveUserId, phone, MobileOtp.PURPOSE_TRANSFER_AUTH, otp.trim(), null);
                } catch (AtmException e) {
                    throw e;
                } catch (Exception e) {
                    throw new AtmException("Transfer OTP verification failed: " + e.getMessage(), 400);
                }
            }
        }

        // Verify PIN hash
        if (session != null) {
            atmPinSecurityService.verifyPinForSession(session, sender, rawPin, "Money Transfer", deviceInfo);
        } else {
            synchronized (getAccountLock(senderAccountId)) {
                BankAccount freshSender = accountRepository.findById(senderAccountId).orElse(sender);
                if (!PasswordHasher.verifyPin(rawPin.trim(), freshSender.getPinHash())) {
                    int newAttempts = freshSender.getFailedAttempts() + 1;
                    if (newAttempts >= 3) {
                        accountRepository.updateFailedAttempts(freshSender.getAccountId(), newAttempts, AccountStatus.LOCKED);
                        throw new AccountLockedException("Incorrect PIN. Maximum failed attempts exceeded. Account is now LOCKED.");
                    } else {
                        accountRepository.updateFailedAttempts(freshSender.getAccountId(), newAttempts, AccountStatus.ACTIVE);
                        int remaining = 3 - newAttempts;
                        throw new InvalidPinException(AtmPinSecurityService.formatRemainingMessage(remaining), remaining, newAttempts, false);
                    }
                } else if (freshSender.getFailedAttempts() > 0) {
                    accountRepository.updateFailedAttempts(freshSender.getAccountId(), 0, AccountStatus.ACTIVE);
                }
            }
        }

        // 5. Validate recipient
        if (recipientAccountNumber == null || recipientAccountNumber.trim().isEmpty()) {
            throw new InvalidRecipientException("Recipient account number is required.");
        }
        String cleanedRecipientAcc = recipientAccountNumber.trim().replaceAll("\\s+", "");
        Optional<BankAccount> recipientOpt = accountRepository.findByAccountNumber(cleanedRecipientAcc);
        if (recipientOpt.isEmpty()) {
            throw new InvalidRecipientException("Recipient account number not found in VaultX system.");
        }
        BankAccount recipient = recipientOpt.get();

        if (recipient.getAccountId().equals(senderAccountId)) {
            throw new InvalidRecipientException("Cannot transfer funds to your own account.");
        }
        if (recipient.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new InvalidRecipientException("Recipient account is not active and cannot receive funds.");
        }

        Long recipientAccountId = recipient.getAccountId();

        // 6. Deadlock prevention: Lock accounts in strictly ascending ID order
        Long firstLockId = Math.min(senderAccountId, recipientAccountId);
        Long secondLockId = Math.max(senderAccountId, recipientAccountId);

        synchronized (getAccountLock(firstLockId)) {
            synchronized (getAccountLock(secondLockId)) {
                Connection conn = null;
                try {
                    conn = DatabaseConnection.getConnection();
                    conn.setAutoCommit(false); // Begin ACID Transaction

                    // Double-check idempotency key inside lock
                    if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                        Optional<Transfer> existing = transferRepository.findByIdempotencyKey(idempotencyKey.trim());
                        if (existing.isPresent()) {
                            conn.rollback();
                            return buildReceipt(
                                    existing.get().getReferenceNumber(),
                                    existing.get().getCreatedAt(),
                                    sender,
                                    recipient,
                                    existing.get().getAmount(),
                                    existing.get().getTransferNote(),
                                    sender.getBalance()
                            );
                        }
                    }

                    // Retrieve fresh balances inside transaction
                    BankAccount currentSender = accountRepository.findById(senderAccountId)
                            .orElseThrow(() -> new AccountNotFoundException("Sender account missing."));
                    BankAccount currentRecipient = accountRepository.findById(recipientAccountId)
                            .orElseThrow(() -> new AccountNotFoundException("Recipient account missing."));

                    // Check balance
                    if (currentSender.getBalance().compareTo(scaledAmount) < 0) {
                        throw new InsufficientBalanceException("Insufficient available balance. Required: ₹"
                                + scaledAmount.toPlainString() + ", Available: ₹" + currentSender.getBalance().toPlainString());
                    }

                    BigDecimal senderNewBal = currentSender.getBalance().subtract(scaledAmount).setScale(2, RoundingMode.HALF_EVEN);
                    BigDecimal recipientNewBal = currentRecipient.getBalance().add(scaledAmount).setScale(2, RoundingMode.HALF_EVEN);

                    // 1. Update sender balance
                    accountRepository.updateBalanceWithConnection(conn, senderAccountId, senderNewBal);

                    // 2. Update recipient balance
                    accountRepository.updateBalanceWithConnection(conn, recipientAccountId, recipientNewBal);

                    // 3. Generate unique transaction reference (e.g. TXF-2026-XXXXXX)
                    String referenceNumber = generateReferenceNumber();

                    // 4. Save transfer record
                    Transfer transfer = new Transfer();
                    transfer.setReferenceNumber(referenceNumber);
                    transfer.setSenderAccountId(senderAccountId);
                    transfer.setRecipientAccountId(recipientAccountId);
                    transfer.setAmount(scaledAmount);
                    transfer.setTransferNote(note != null && !note.trim().isEmpty() ? note.trim() : null);
                    transfer.setStatus("COMPLETED");
                    transfer.setIdempotencyKey(idempotencyKey != null && !idempotencyKey.trim().isEmpty() ? idempotencyKey.trim() : null);
                    transfer.setCreatedAt(LocalDateTime.now());
                    transferRepository.saveWithConnection(conn, transfer);

                    // 5. Save sender transaction entry (Outflow: TRANSFER_SENT)
                    TransferTransaction senderTx = new TransferTransaction(
                            senderAccountId, TransactionType.TRANSFER_SENT, scaledAmount, senderNewBal
                    );
                    senderTx.setCreatedAt(transfer.getCreatedAt());
                    senderTx.setReferenceNumber(referenceNumber + "-S");
                    transactionRepository.saveWithConnection(conn, senderTx);

                    // 6. Save recipient transaction entry (Inflow: TRANSFER_RECEIVED)
                    TransferTransaction recipientTx = new TransferTransaction(
                            recipientAccountId, TransactionType.TRANSFER_RECEIVED, scaledAmount, recipientNewBal
                    );
                    recipientTx.setCreatedAt(transfer.getCreatedAt());
                    recipientTx.setReferenceNumber(referenceNumber + "-R");
                    transactionRepository.saveWithConnection(conn, recipientTx);

                    // Commit transaction atomically
                    conn.commit();

                    // Send post-commit SMS alerts to sender and recipient if opted-in
                    if (smsService != null) {
                        try {
                            smsService.sendTransactionAlert(
                                    currentSender.getUserId(),
                                    currentSender.getAccountNumber(),
                                    scaledAmount,
                                    senderNewBal,
                                    TransactionType.TRANSFER_SENT,
                                    referenceNumber
                            );
                        } catch (Exception ex) {
                            LOGGER.log(Level.WARNING, "Failed to dispatch sender transfer SMS alert: " + ex.getMessage());
                        }

                        try {
                            smsService.sendTransactionAlert(
                                    currentRecipient.getUserId(),
                                    currentRecipient.getAccountNumber(),
                                    scaledAmount,
                                    recipientNewBal,
                                    TransactionType.TRANSFER_RECEIVED,
                                    referenceNumber
                            );
                        } catch (Exception ex) {
                            LOGGER.log(Level.WARNING, "Failed to dispatch recipient transfer SMS alert: " + ex.getMessage());
                        }
                    }

                    return buildReceipt(
                            referenceNumber,
                            transfer.getCreatedAt(),
                            currentSender,
                            currentRecipient,
                            scaledAmount,
                            note,
                            senderNewBal
                    );

                } catch (Exception ex) {
                    if (conn != null) {
                        try {
                            conn.rollback();
                        } catch (Exception ignored) {}
                    }
                    if (ex instanceof AtmException) {
                        throw (AtmException) ex;
                    }
                    throw new TransferFailedException("Transfer failed due to a database error: " + ex.getMessage(), ex);
                } finally {
                    if (conn != null) {
                        try {
                            conn.setAutoCommit(true);
                            conn.close();
                        } catch (SQLException ignored) {}
                    }
                }
            }
        }
    }

    /**
     * Retrieves transfer history associated with an account (as sender or recipient).
     */
    public List<Transfer> getTransferHistory(Long accountId) throws SQLException {
        return transferRepository.findByAccountId(accountId);
    }

    /**
     * Looks up transfer details by reference number with account authorization check.
     */
    public TransferReceipt getTransferReceiptByReference(Long accountId, String referenceNumber)
            throws AtmException, SQLException {
        Optional<Transfer> transferOpt = transferRepository.findByReferenceNumber(referenceNumber);
        if (transferOpt.isEmpty()) {
            throw new TransferFailedException("Transfer record not found for reference: " + referenceNumber, 404);
        }

        Transfer t = transferOpt.get();
        if (!t.getSenderAccountId().equals(accountId) && !t.getRecipientAccountId().equals(accountId)) {
            throw new TransferFailedException("Unauthorized to view this transfer record.", 403);
        }

        Optional<BankAccount> senderOpt = accountRepository.findById(t.getSenderAccountId());
        Optional<BankAccount> recipientOpt = accountRepository.findById(t.getRecipientAccountId());
        if (senderOpt.isEmpty() || recipientOpt.isEmpty()) {
            throw new TransferFailedException("Associated account data missing.", 500);
        }

        return buildReceipt(
                t.getReferenceNumber(),
                t.getCreatedAt(),
                senderOpt.get(),
                recipientOpt.get(),
                t.getAmount(),
                t.getTransferNote(),
                senderOpt.get().getBalance()
        );
    }

    // =========================================================================
    // HELPER METHODS
    // =========================================================================

    private TransferReceipt buildReceipt(String ref, LocalDateTime timestamp,
                                         BankAccount sender, BankAccount recipient,
                                         BigDecimal amount, String note, BigDecimal updatedSenderBalance) {
        String tsStr = (timestamp != null ? timestamp : LocalDateTime.now()).format(TIMESTAMP_FORMATTER);
        return new TransferReceipt(
                ref,
                tsStr,
                maskAccountNumber(sender.getAccountNumber()),
                sender.getHolderName(),
                maskAccountNumber(recipient.getAccountNumber()),
                maskName(recipient.getHolderName()),
                amount,
                BigDecimal.ZERO,
                amount,
                note,
                updatedSenderBalance,
                "SUCCESS"
        );
    }

    public static String maskName(String fullName) {
        if (fullName == null || fullName.trim().isEmpty()) {
            return "Valued Customer";
        }
        String[] tokens = fullName.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tokens.length; i++) {
            String word = tokens[i];
            if (word.length() <= 1) {
                sb.append(word);
            } else {
                sb.append(word.charAt(0));
                for (int c = 1; c < word.length(); c++) {
                    sb.append("*");
                }
            }
            if (i < tokens.length - 1) {
                sb.append(" ");
            }
        }
        return sb.toString();
    }

    public static String maskAccountNumber(String acc) {
        if (acc == null || acc.length() < 4) {
            return "•••• ****";
        }
        return "•••• •••• " + acc.substring(acc.length() - 4);
    }

    public static String generateReferenceNumber() {
        int randomVal = 100000 + RANDOM.nextInt(900000);
        return "TXF-2026-" + randomVal;
    }
}

