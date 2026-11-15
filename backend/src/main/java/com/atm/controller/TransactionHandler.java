package com.atm.controller;

import com.atm.exception.UnauthorizedException;
import com.atm.model.Transaction;
import com.atm.model.TransactionType;
import com.atm.service.TransactionService;
import com.atm.util.JsonUtil;
import com.atm.util.SessionManager;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.URI;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller handling transaction history queries, summaries via Stream API, and CSV downloads.
 * Routes: GET /api/transactions, GET /api/transactions/summary, GET /api/transactions/export.
 */
public class TransactionHandler extends BaseHandler {

    private final TransactionService transactionService;
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public TransactionHandler() {
        this.transactionService = new TransactionService();
    }

    public TransactionHandler(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        URI uri = exchange.getRequestURI();
        String path = uri.getPath();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            handleOptions(exchange);
            return;
        }

        try {
            SessionManager.Session session = requireAuthentication(exchange);
            Long accountId = session.getAccountId();

            if (!"GET".equalsIgnoreCase(method)) {
                sendJsonResponse(exchange, 405, JsonUtil.createErrorResponse("Method Not Allowed", 405));
                return;
            }

            if (path.endsWith("/summary")) {
                handleSummary(exchange, accountId);
            } else if (path.endsWith("/export")) {
                handleExport(exchange, accountId, session);
            } else if (path.endsWith("/transactions") || path.endsWith("/transactions/")) {
                handleList(exchange, accountId, uri.getQuery());
            } else {
                sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Endpoint not found", 404));
            }

        } catch (UnauthorizedException e) {
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401));
        } catch (Exception ex) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Internal Server Error: " + ex.getMessage(), 500));
        }
    }

    private void handleList(HttpExchange exchange, Long accountId, String query) throws IOException {
        try {
            TransactionType filterType = null;
            if (query != null && query.contains("type=")) {
                String[] params = query.split("&");
                for (String p : params) {
                    if (p.startsWith("type=")) {
                        String val = p.substring("type=".length()).trim();
                        if (!"ALL".equalsIgnoreCase(val) && !val.isEmpty()) {
                            filterType = TransactionType.fromString(val);
                        }
                    }
                }
            }

            List<Transaction> list;
            if (filterType != null) {
                list = transactionService.filterByType(accountId, filterType);
            } else {
                list = transactionService.getTransactionsForAccount(accountId);
            }

            List<Map<String, Object>> resultList = new ArrayList<>();
            for (Transaction tx : list) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("transactionId", tx.getTransactionId());
                map.put("referenceNumber", tx.getReferenceNumber());
                map.put("type", tx.getTransactionType().name());
                map.put("amount", tx.getAmount());
                map.put("currency", tx.getCurrency() != null ? tx.getCurrency() : "INR");
                map.put("balanceAfter", tx.getBalanceAfter());
                map.put("status", tx.getStatus().name());
                map.put("timestamp", tx.getCreatedAt().format(FORMATTER));
                resultList.add(map);
            }

            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Transactions retrieved successfully", resultList));

        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database error querying transactions: " + e.getMessage(), 500));
        }
    }

    private void handleSummary(HttpExchange exchange, Long accountId) throws IOException {
        try {
            Map<String, Object> summary = transactionService.getTransactionSummary(accountId);
            summary.put("baseCurrency", "INR");
            sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Transaction summary computed successfully", summary));
        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database error computing summary: " + e.getMessage(), 500));
        }
    }

    private void handleExport(HttpExchange exchange, Long accountId, SessionManager.Session session) throws IOException {
        try {
            String csv = transactionService.exportToCsv(accountId);
            String filename = "transactions_" + session.getAccountNumber() + ".csv";
            sendTextResponse(exchange, 200, csv, "text/csv; charset=UTF-8", "attachment; filename=\"" + filename + "\"");
        } catch (SQLException e) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Database error exporting CSV: " + e.getMessage(), 500));
        }
    }
}

