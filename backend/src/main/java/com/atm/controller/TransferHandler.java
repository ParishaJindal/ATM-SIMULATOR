package com.atm.controller;

import com.atm.exception.AccountLockedException;
import com.atm.exception.AccountNotFoundException;
import com.atm.exception.AtmException;
import com.atm.exception.InsufficientBalanceException;
import com.atm.exception.InvalidAmountException;
import com.atm.exception.InvalidPinException;
import com.atm.exception.InvalidRecipientException;
import com.atm.exception.TransferFailedException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.Transfer;
import com.atm.model.TransferReceipt;
import com.atm.service.TransferService;
import com.atm.util.JsonUtil;
import com.atm.util.SessionManager;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller handling money transfers between accounts.
 * Routes:
 *   POST /api/transfers/validate-recipient
 *   POST /api/transfers
 *   GET  /api/transfers/history
 *   GET  /api/transfers/{referenceNumber}
 */
public class TransferHandler extends BaseHandler {

    private final TransferService transferService;

    public TransferHandler() {
        this.transferService = new TransferService();
    }

    public TransferHandler(TransferService transferService) {
        this.transferService = transferService;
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
            SessionManager.Session session = requireAuthentication(exchange);
            Long accountId = session.getAccountId();
            if (accountId == null) {
                sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("No active bank account associated with current session.", 400));
                return;
            }

            if ("POST".equalsIgnoreCase(method) && path.endsWith("/validate-recipient")) {
                handleValidateRecipient(exchange, accountId);
            } else if ("POST".equalsIgnoreCase(method) && path.endsWith("/request-otp")) {
                handleRequestTransferOtp(exchange, session.getUserId(), accountId);
            } else if ("POST".equalsIgnoreCase(method) && (path.equals("/api/transfers") || path.equals("/api/transfers/"))) {
                handleExecuteTransfer(exchange, session, session.getUserId(), accountId);
            } else if ("GET".equalsIgnoreCase(method) && path.endsWith("/history")) {
                handleTransferHistory(exchange, accountId);
            } else if ("GET".equalsIgnoreCase(method) && path.startsWith("/api/transfers/")) {
                String ref = path.substring("/api/transfers/".length()).trim();
                handleGetByReference(exchange, accountId, ref);
            } else {
                sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Endpoint not found", 404));
            }

        } catch (UnauthorizedException e) {
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401));
        } catch (Exception e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Internal Server Error: " + e.getMessage(), 500));
        }
    }

    private void handleValidateRecipient(HttpExchange exchange, Long senderAccountId) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.fromJson(body);
        String recipientAcc = (String) req.get("recipientAccountNumber");

        try {
            Map<String, Object> validation = transferService.validateRecipient(senderAccountId, recipientAcc);
            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Recipient verified successfully", validation));
        } catch (InvalidRecipientException e) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse(e.getMessage(), 400));
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database error validating recipient: " + e.getMessage(), 500));
        }
    }

    private void handleRequestTransferOtp(HttpExchange exchange, Long senderUserId, Long senderAccountId) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.fromJson(body);

        String recipientAccountNumber = (String) req.get("recipientAccountNumber");
        Object amountObj = req.get("amount");
        BigDecimal amount = BigDecimal.ZERO;
        if (amountObj != null) {
            try {
                amount = new BigDecimal(amountObj.toString().trim());
            } catch (NumberFormatException e) {
                sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("Invalid amount format. Please enter a valid number.", 400));
                return;
            }
        }

        try {
            Map<String, Object> result = transferService.requestTransferOtp(
                    senderAccountId, senderUserId, amount
            );
            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Transfer verification code dispatched.", result));
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (Exception e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Failed to dispatch transfer OTP: " + e.getMessage(), 500));
        }
    }

    private void handleExecuteTransfer(HttpExchange exchange, SessionManager.Session session, Long senderUserId, Long senderAccountId) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.fromJson(body);

        String recipientAccountNumber = (String) req.get("recipientAccountNumber");
        String pin = (String) req.get("pin");
        String note = (String) req.get("note");
        String idempotencyKey = (String) req.get("idempotencyKey");
        String otp = (String) req.get("otp");

        String ua = exchange.getRequestHeaders().getFirst("User-Agent");
        String deviceInfo = com.atm.util.UserAgentUtil.parseClientLabel(ua);

        Object amountObj = req.get("amount");
        BigDecimal amount = BigDecimal.ZERO;
        if (amountObj != null) {
            try {
                amount = new BigDecimal(amountObj.toString().trim());
            } catch (NumberFormatException e) {
                sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("Invalid amount format. Please enter a valid number.", 400));
                return;
            }
        }

        try {
            TransferReceipt receipt = transferService.executeTransfer(
                    session, senderAccountId, senderUserId, recipientAccountNumber, amount, pin, note, idempotencyKey, otp, deviceInfo
            );
            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Transfer executed successfully.", receipt));

        } catch (UnauthorizedException e) {
            String expireCookie = SessionManager.buildCookieHeader("", true);
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401), expireCookie);
        } catch (InvalidPinException e) {
            Map<String, Object> err = JsonUtil.createErrorResponse(e.getMessage(), 401);
            err.put("pinError", true);
            err.put("failedAttempts", e.getFailedAttempts());
            err.put("remainingAttempts", e.getRemainingAttempts());
            err.put("maxAttempts", e.getMaxAttempts());
            err.put("loggedOut", e.isLoggedOut());
            String cookieHeader = e.isLoggedOut() ? SessionManager.buildCookieHeader("", true) : null;
            sendJsonResponse(exchange, 401, err, cookieHeader);
        } catch (AccountLockedException e) {
            sendJsonResponse(exchange, 403, JsonUtil.createErrorResponse(e.getMessage(), 403));
        } catch (InsufficientBalanceException e) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse(e.getMessage(), 400));
        } catch (InvalidRecipientException | InvalidAmountException e) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse(e.getMessage(), 400));
        } catch (AccountNotFoundException e) {
            sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse(e.getMessage(), 404));
        } catch (TransferFailedException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database execution error: " + e.getMessage(), 500));
        }
    }

    private void handleTransferHistory(HttpExchange exchange, Long accountId) throws IOException {
        try {
            List<Transfer> transfers = transferService.getTransferHistory(accountId);
            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Transfer history retrieved", transfers));
        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database query error: " + e.getMessage(), 500));
        }
    }

    private void handleGetByReference(HttpExchange exchange, Long accountId, String ref) throws IOException {
        if (ref == null || ref.isEmpty()) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("Reference number is required.", 400));
            return;
        }

        try {
            TransferReceipt receipt = transferService.getTransferReceiptByReference(accountId, ref);
            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Transfer details retrieved", receipt));
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database query error: " + e.getMessage(), 500));
        }
    }
}

