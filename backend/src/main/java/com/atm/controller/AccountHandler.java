package com.atm.controller;

import com.atm.exception.AccountNotFoundException;
import com.atm.exception.InsufficientBalanceException;
import com.atm.exception.InvalidAmountException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.BankAccount;
import com.atm.model.Transaction;
import com.atm.service.ATMService;
import com.atm.util.JsonUtil;
import com.atm.util.SessionManager;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Controller handling core banking operations (Balance Check, Deposit, Withdrawal).
 * Routes: GET /api/account/balance, POST /api/account/deposit, POST /api/account/withdraw.
 */
public class AccountHandler extends BaseHandler {

    private final ATMService atmService;
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public AccountHandler() {
        this.atmService = new ATMService();
    }

    public AccountHandler(ATMService atmService) {
        this.atmService = atmService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            handleOptions(exchange);
            return;
        }

        try {
            // All account operations require valid session authentication
            SessionManager.Session session = requireAuthentication(exchange);
            Long accountId = session.getAccountId();

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/balance")) {
                handleCheckBalance(exchange, accountId, session);
            } else if ("POST".equalsIgnoreCase(method) && path.endsWith("/deposit")) {
                handleDeposit(exchange, accountId, session);
            } else if ("POST".equalsIgnoreCase(method) && path.endsWith("/withdraw")) {
                handleWithdraw(exchange, accountId, session);
            } else {
                sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Endpoint not found", 404));
            }

        } catch (UnauthorizedException e) {
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401));
        } catch (Exception ex) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Internal Server Error: " + ex.getMessage(), 500));
        }
    }

    private void handleCheckBalance(HttpExchange exchange, Long accountId, SessionManager.Session session) throws IOException {
        try {
            BankAccount account = atmService.getAccountDetails(accountId);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("accountId", account.getAccountId());
            data.put("accountNumber", account.getAccountNumber());
            data.put("maskedAccount", account.getMaskedAccountNumber());
            data.put("holderName", account.getHolderName());
            data.put("balance", account.getBalance());
            data.put("currency", account.getBaseCurrency() != null ? account.getBaseCurrency() : "INR");
            data.put("baseCurrency", "INR");
            data.put("accountStatus", account.getAccountStatus().name());
            data.put("accountType", "VaultX Standard Savings");
            if (account.getCreatedAt() != null) {
                data.put("createdAt", account.getCreatedAt().format(FORMATTER));
            }

            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Balance retrieved successfully", data));

        } catch (AccountNotFoundException e) {
            sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse(e.getMessage(), 404));
        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database error checking balance: " + e.getMessage(), 500));
        }
    }

    private void handleDeposit(HttpExchange exchange, Long accountId, SessionManager.Session session) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);

        BigDecimal amount = extractAmount(req.get("amount"));
        if (amount == null) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("Invalid or missing 'amount'. Must be a positive decimal number.", 400));
            return;
        }

        try {
            Transaction tx = atmService.deposit(accountId, amount);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("transactionId", tx.getTransactionId());
            data.put("referenceNumber", tx.getReferenceNumber());
            data.put("type", tx.getTransactionType().name());
            data.put("amount", tx.getAmount());
            data.put("newBalance", tx.getBalanceAfter());
            data.put("status", tx.getStatus().name());
            data.put("currency", "INR");
            data.put("timestamp", tx.getCreatedAt().format(FORMATTER));

            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Deposit of ₹" + tx.getAmount() + " processed successfully.", data));

        } catch (InvalidAmountException e) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse(e.getMessage(), 400));
        } catch (AccountNotFoundException e) {
            sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse(e.getMessage(), 404));
        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database error executing deposit: " + e.getMessage(), 500));
        }
    }

    private void handleWithdraw(HttpExchange exchange, Long accountId, SessionManager.Session session) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);

        BigDecimal amount = extractAmount(req.get("amount"));
        if (amount == null) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("Invalid or missing 'amount'. Must be a positive decimal number.", 400));
            return;
        }

        try {
            Transaction tx = atmService.withdraw(accountId, amount);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("transactionId", tx.getTransactionId());
            data.put("referenceNumber", tx.getReferenceNumber());
            data.put("type", tx.getTransactionType().name());
            data.put("amount", tx.getAmount());
            data.put("newBalance", tx.getBalanceAfter());
            data.put("status", tx.getStatus().name());
            data.put("currency", "INR");
            data.put("timestamp", tx.getCreatedAt().format(FORMATTER));

            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Withdrawal of ₹" + tx.getAmount() + " dispensed successfully.", data));

        } catch (InvalidAmountException | InsufficientBalanceException e) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse(e.getMessage(), 400));
        } catch (AccountNotFoundException e) {
            sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse(e.getMessage(), 404));
        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database error executing withdrawal: " + e.getMessage(), 500));
        }
    }

    private BigDecimal extractAmount(Object obj) {
        if (obj == null) return null;
        try {
            if (obj instanceof BigDecimal) {
                return (BigDecimal) obj;
            }
            if (obj instanceof Number) {
                return BigDecimal.valueOf(((Number) obj).doubleValue());
            }
            String str = obj.toString().trim();
            if (str.isEmpty()) return null;
            return new BigDecimal(str);
        } catch (Exception ex) {
            return null;
        }
    }
}

