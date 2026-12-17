package com.atm.service;

import com.atm.exception.AtmException;
import com.atm.exception.ForbiddenException;
import com.atm.exception.ReceiptNotFoundException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.BankAccount;
import com.atm.model.Receipt;
import com.atm.model.Transaction;
import com.atm.model.TransactionStatus;
import com.atm.model.TransactionType;
import com.atm.model.Transfer;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.ReceiptRepository;
import com.atm.repository.TransactionRepository;
import com.atm.repository.TransferRepository;
import com.atm.repository.UserRepository;
import com.atm.util.ReceiptFormatter;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Service managing digital ATM receipts:
 * - Immediate post-transaction retrieval
 * - Historical receipt lookups by unique reference number
 * - Ownership & participant authorization enforcement
 * - Precise historical balance after transaction
 * - Masked PII formatting (names, account numbers)
 */
public class ReceiptService {

    private final ReceiptRepository receiptRepository;
    private final TransactionRepository transactionRepository;
    private final TransferRepository transferRepository;
    private final AccountRepository accountRepository;
    private final UserRepository userRepository;

    public ReceiptService() {
        this.receiptRepository = new ReceiptRepository();
        this.transactionRepository = new TransactionRepository();
        this.transferRepository = new TransferRepository();
        this.accountRepository = new AccountRepository();
        this.userRepository = new UserRepository();
    }

    public ReceiptService(ReceiptRepository receiptRepository,
                          TransactionRepository transactionRepository,
                          TransferRepository transferRepository,
                          AccountRepository accountRepository,
                          UserRepository userRepository) {
        this.receiptRepository = receiptRepository;
        this.transactionRepository = transactionRepository;
        this.transferRepository = transferRepository;
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
    }

    /**
     * Retrieves an official receipt for a transaction or transfer by reference number.
     * Enforces that the currentAccountId is either the owner of the transaction or a participant in the transfer.
     */
    public Receipt getReceipt(String referenceNumber, Long currentAccountId)
            throws SQLException, AtmException {

        if (currentAccountId == null) {
            throw new UnauthorizedException("Authentication required to access digital receipts");
        }

        if (referenceNumber == null || referenceNumber.trim().isEmpty()) {
            throw new ReceiptNotFoundException("Transaction reference number cannot be empty");
        }

        String ref = referenceNumber.trim();

        // 1. First check if it matches an account-to-account transfer
        Optional<Transfer> transferOpt = receiptRepository.findTransferByReference(ref);
        if (transferOpt.isPresent()) {
            Transfer transfer = transferOpt.get();
            return buildTransferReceipt(transfer, currentAccountId);
        }

        // 2. Check if it's a transfer reference with a transaction suffix (e.g. TXF-...-S or TXF-...-R)
        if (ref.contains("-S") || ref.contains("-R")) {
            String stripped = ref.replace("-S", "").replace("-R", "");
            Optional<Transfer> strippedOpt = receiptRepository.findTransferByReference(stripped);
            if (strippedOpt.isPresent()) {
                return buildTransferReceipt(strippedOpt.get(), currentAccountId);
            }
        }

        // 3. Next check if it matches a transaction in transactions table by reference
        Optional<Transaction> txOpt = receiptRepository.findTransactionByReference(ref);
        if (txOpt.isPresent()) {
            return buildVerifiedTransactionReceipt(txOpt.get(), currentAccountId);
        }

        // 4. Also support lookup by numeric transaction ID (e.g. "51", "TXN-51", "#TXN-51")
        String normalizedId = ref.replaceFirst("^(?i)#?TXN-?", "").trim();
        if (normalizedId.matches("^\\d+$") && transactionRepository != null) {
            try {
                long txId = Long.parseLong(normalizedId);
                Optional<Transaction> byIdOpt = transactionRepository.findById(txId);
                if (byIdOpt.isPresent()) {
                    return buildVerifiedTransactionReceipt(byIdOpt.get(), currentAccountId);
                }
            } catch (NumberFormatException ignored) {
            }
        }

        // 5. Not found in transfers or transactions
        throw new ReceiptNotFoundException("Receipt not found for reference number: " + ref);
    }

    private Receipt buildVerifiedTransactionReceipt(Transaction tx, Long currentAccountId)
            throws SQLException, AtmException {
        if (!currentAccountId.equals(tx.getAccountId())) {
            throw new ForbiddenException("Access denied: You are not authorized to view this receipt");
        }

        if (tx.getStatus() != TransactionStatus.SUCCESS) {
            throw new ReceiptNotFoundException("No successful receipt available for uncommitted or failed transaction");
        }

        if (tx.getTransactionType() == TransactionType.TRANSFER_SENT ||
            tx.getTransactionType() == TransactionType.TRANSFER_RECEIVED ||
            tx.getTransactionType() == TransactionType.TRANSFER) {

            Optional<Transfer> relatedTransfer = receiptRepository.findTransferForTransaction(tx);
            if (relatedTransfer.isPresent()) {
                return buildTransferReceipt(relatedTransfer.get(), currentAccountId);
            }
        }

        return buildTransactionReceipt(tx);
    }

    /**
     * Builds a Receipt object from a standard Deposit or Withdrawal transaction.
     */
    private Receipt buildTransactionReceipt(Transaction tx) throws SQLException, AtmException {
        BankAccount account = accountRepository.findById(tx.getAccountId())
                .orElseThrow(() -> new ReceiptNotFoundException("Account record not found"));

        String rawHolderName = account.getHolderName();
        if (account.getUserId() != null) {
            Optional<User> userOpt = userRepository.findById(account.getUserId());
            if (userOpt.isPresent() && userOpt.get().getFullName() != null && !userOpt.get().getFullName().isBlank()) {
                rawHolderName = userOpt.get().getFullName();
            }
        }

        Receipt receipt = new Receipt();
        receipt.setReferenceNumber(tx.getReferenceNumber());
        receipt.setTransactionType(tx.getTransactionType().name());
        receipt.setStatus("SUCCESSFUL");
        receipt.setRawTimestamp(tx.getCreatedAt());
        receipt.setTransactionDate(ReceiptFormatter.formatDate(tx.getCreatedAt()));
        receipt.setTransactionTime(ReceiptFormatter.formatTime(tx.getCreatedAt()));

        receipt.setAccountHolder(ReceiptFormatter.maskName(rawHolderName));
        receipt.setMaskedAccountNumber(ReceiptFormatter.maskAccountNumber(account.getAccountNumber()));

        receipt.setAmount(tx.getAmount());
        receipt.setFormattedAmount(ReceiptFormatter.formatAmount(tx.getAmount()));

        receipt.setBalanceAfter(tx.getBalanceAfter());
        receipt.setFormattedBalanceAfter(ReceiptFormatter.formatAmount(tx.getBalanceAfter()));

        String curr = tx.getCurrency() != null ? tx.getCurrency() : "INR";
        receipt.setCurrency(curr);
        receipt.setCurrencySymbol("INR".equalsIgnoreCase(curr) ? "₹" : ("USD".equalsIgnoreCase(curr) ? "$" : ("EUR".equalsIgnoreCase(curr) ? "€" : "£")));

        return receipt;
    }

    /**
     * Builds a Receipt object from an account-to-account transfer.
     */
    private Receipt buildTransferReceipt(Transfer transfer, Long currentAccountId) throws SQLException, AtmException {
        // Enforce participation authorization: sender or recipient only
        boolean isSender = currentAccountId.equals(transfer.getSenderAccountId());
        boolean isRecipient = currentAccountId.equals(transfer.getRecipientAccountId());

        if (!isSender && !isRecipient) {
            throw new ForbiddenException("Access denied: You are not an authorized participant of this transfer");
        }

        if (transfer.getStatus() != null &&
            !"COMPLETED".equalsIgnoreCase(transfer.getStatus()) &&
            !"SUCCESS".equalsIgnoreCase(transfer.getStatus())) {
            throw new ReceiptNotFoundException("Receipt unavailable for transfer with status: " + transfer.getStatus());
        }

        BankAccount senderAcc = accountRepository.findById(transfer.getSenderAccountId())
                .orElseThrow(() -> new ReceiptNotFoundException("Sender account record not found"));
        BankAccount recipientAcc = accountRepository.findById(transfer.getRecipientAccountId())
                .orElseThrow(() -> new ReceiptNotFoundException("Recipient account record not found"));

        String senderName = senderAcc.getHolderName();
        if (senderAcc.getUserId() != null) {
            Optional<User> u = userRepository.findById(senderAcc.getUserId());
            if (u.isPresent() && u.get().getFullName() != null) {
                senderName = u.get().getFullName();
            }
        }

        String recipientName = recipientAcc.getHolderName();
        if (recipientAcc.getUserId() != null) {
            Optional<User> u = userRepository.findById(recipientAcc.getUserId());
            if (u.isPresent() && u.get().getFullName() != null) {
                recipientName = u.get().getFullName();
            }
        }

        Receipt receipt = new Receipt();
        receipt.setReferenceNumber(transfer.getReferenceNumber());
        receipt.setTransactionType("TRANSFER");
        receipt.setStatus("SUCCESSFUL");
        receipt.setRawTimestamp(transfer.getCreatedAt());
        receipt.setTransactionDate(ReceiptFormatter.formatDate(transfer.getCreatedAt()));
        receipt.setTransactionTime(ReceiptFormatter.formatTime(transfer.getCreatedAt()));

        receipt.setSenderMaskedAccount(ReceiptFormatter.maskAccountNumber(senderAcc.getAccountNumber()));
        receipt.setSenderMaskedName(ReceiptFormatter.maskName(senderName));

        receipt.setRecipientMaskedAccount(ReceiptFormatter.maskAccountNumber(recipientAcc.getAccountNumber()));
        receipt.setRecipientMaskedName(ReceiptFormatter.maskName(recipientName));

        receipt.setTransferNote(transfer.getTransferNote());
        receipt.setIsSender(isSender);

        receipt.setAccountHolder(isSender ? receipt.getSenderMaskedName() : receipt.getRecipientMaskedName());
        receipt.setMaskedAccountNumber(isSender ? receipt.getSenderMaskedAccount() : receipt.getRecipientMaskedAccount());

        receipt.setAmount(transfer.getAmount());
        receipt.setFormattedAmount(ReceiptFormatter.formatAmount(transfer.getAmount()));

        // Find historical resulting balance from the matching transactions table row
        BigDecimal historicalBalance = findTransferHistoricalBalance(transfer, currentAccountId, isSender);
        receipt.setBalanceAfter(historicalBalance);
        receipt.setFormattedBalanceAfter(ReceiptFormatter.formatAmount(historicalBalance));

        String curr = transfer.getCurrency() != null ? transfer.getCurrency() : "INR";
        receipt.setCurrency(curr);
        receipt.setCurrencySymbol("INR".equalsIgnoreCase(curr) ? "₹" : ("USD".equalsIgnoreCase(curr) ? "$" : ("EUR".equalsIgnoreCase(curr) ? "€" : "£")));

        return receipt;
    }

    /**
     * Retrieves the historical balance immediately after this transfer from the transactions table.
     */
    private BigDecimal findTransferHistoricalBalance(Transfer transfer, Long currentAccountId, boolean isSender) throws SQLException {
        TransactionType expectedType = isSender ? TransactionType.TRANSFER_SENT : TransactionType.TRANSFER_RECEIVED;
        List<Transaction> accountTxList = transactionRepository.findByAccountId(currentAccountId);
        for (Transaction tx : accountTxList) {
            if (tx.getTransactionType() == expectedType &&
                tx.getAmount().compareTo(transfer.getAmount()) == 0) {
                // If tx has reference or close timestamp
                if (tx.getReferenceNumber() != null && tx.getReferenceNumber().startsWith(transfer.getReferenceNumber())) {
                    return tx.getBalanceAfter();
                }
            }
        }

        // Fallback: search by type and amount if reference suffix differs
        for (Transaction tx : accountTxList) {
            if (tx.getTransactionType() == expectedType &&
                tx.getAmount().compareTo(transfer.getAmount()) == 0) {
                return tx.getBalanceAfter();
            }
        }

        // Fallback to current balance if historical balance was missing (legacy records)
        return accountRepository.findById(currentAccountId)
                .map(BankAccount::getBalance)
                .orElse(BigDecimal.ZERO);
    }

    /**
     * Returns a list of recent receipts for the authenticated user's account.
     */
    public List<Receipt> getRecentReceipts(Long currentAccountId, int limit) throws SQLException {
        if (currentAccountId == null) {
            return new ArrayList<>();
        }
        List<Transaction> transactions = receiptRepository.findRecentReceiptTransactionsByAccountId(currentAccountId, limit);
        List<Receipt> receipts = new ArrayList<>();
        for (Transaction tx : transactions) {
            try {
                receipts.add(getReceipt(tx.getReferenceNumber(), currentAccountId));
            } catch (Exception ignored) {
                // Ignore any individual receipt mapping issues
            }
        }
        return receipts;
    }
}
