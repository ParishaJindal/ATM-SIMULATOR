package com.atm.controller;

import com.atm.exception.AtmException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.AnalyticsSummary;
import com.atm.model.BalanceTrendPoint;
import com.atm.model.BankAccount;
import com.atm.model.DailyFrequencyPoint;
import com.atm.model.MonthlyTransactionSummary;
import com.atm.model.TransactionCategorySummary;
import com.atm.repository.AccountRepository;
import com.atm.service.AnalyticsService;
import com.atm.util.JsonUtil;
import com.atm.util.SessionManager;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * REST API Controller serving analytical summaries, time-series charts,
 * category distributions, and CSV report downloads.
 *
 * Demonstrates: Controller pattern, HTTP routing, Query parameter parsing,
 * Session authorization, and RESTful JSON responses.
 */
public class AnalyticsHandler extends BaseHandler {

    private static final Logger LOGGER = Logger.getLogger(AnalyticsHandler.class.getName());

    private final AnalyticsService analyticsService;
    private final AccountRepository accountRepository;

    public AnalyticsHandler() {
        this.analyticsService = new AnalyticsService();
        this.accountRepository = new AccountRepository();
    }

    public AnalyticsHandler(AnalyticsService analyticsService, AccountRepository accountRepository) {
        this.analyticsService = analyticsService;
        this.accountRepository = accountRepository;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        URI uri = exchange.getRequestURI();
        String path = uri.getPath();

        if ("OPTIONS".equals(method)) {
            handleOptions(exchange);
            return;
        }

        if (!"GET".equals(method)) {
            sendJsonResponse(exchange, 405, JsonUtil.createErrorResponse("Method not allowed. Only GET is supported.", 405));
            return;
        }

        try {
            // Strictly enforce authentication from session token
            SessionManager.Session session = requireAuthentication(exchange);
            Long accountId = resolveAccountId(session);

            if (accountId == null) {
                sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse("No bank account found for authenticated user session.", 401));
                return;
            }

            Map<String, String> queryParams = parseQueryParams(uri.getQuery());
            String range = queryParams.get("range");
            String customStart = queryParams.get("startDate");
            String customEnd = queryParams.get("endDate");

            LocalDate[] dates = analyticsService.resolveDateRange(range, customStart, customEnd);
            LocalDate start = dates[0];
            LocalDate end = dates[1];
            String periodLabel = analyticsService.resolvePeriodLabel(range, start, end);

            // Sub-resource routing
            if (path.endsWith("/summary")) {
                AnalyticsSummary summary = analyticsService.getSummary(accountId, start, end, periodLabel);
                sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Analytics summary retrieved.", summary));

            } else if (path.endsWith("/monthly")) {
                List<MonthlyTransactionSummary> monthly = analyticsService.getMonthlySummaries(accountId, start, end);
                sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Monthly summary retrieved.", monthly));

            } else if (path.endsWith("/distribution")) {
                List<TransactionCategorySummary> dist = analyticsService.getCategoryBreakdown(accountId, start, end);
                sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Transaction distribution retrieved.", dist));

            } else if (path.endsWith("/balance-trend")) {
                List<BalanceTrendPoint> trend = analyticsService.getBalanceTrend(accountId, start, end);
                sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Balance trend retrieved.", trend));

            } else if (path.endsWith("/frequency")) {
                List<DailyFrequencyPoint> freq = analyticsService.getTransactionFrequency(accountId, start, end);
                sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Transaction frequency retrieved.", freq));

            } else if (path.endsWith("/export")) {
                handleCsvExport(exchange, accountId, range, customStart, customEnd);

            } else {
                // Default /overview endpoint delivering complete aggregated data
                Map<String, Object> overview = analyticsService.getOverview(accountId, range, customStart, customEnd);
                sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Analytics overview retrieved.", overview));
            }

        } catch (UnauthorizedException e) {
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401));
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (Exception e) {
            LOGGER.severe("Error handling analytics request: " + e.getMessage());
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Internal server error calculating analytics: " + e.getMessage(), 500));
        }
    }

    private Long resolveAccountId(SessionManager.Session session) throws SQLException {
        if (session.getAccountId() != null) {
            return session.getAccountId();
        }
        if (session.getUserId() != null) {
            Optional<BankAccount> accOpt = accountRepository.findByUserId(session.getUserId());
            if (accOpt.isPresent()) {
                return accOpt.get().getAccountId();
            }
        }
        return null;
    }

    private void handleCsvExport(HttpExchange exchange, Long accountId, String range, String customStart, String customEnd)
            throws IOException, SQLException, AtmException {

        String csvData = analyticsService.generateCsvReport(accountId, range, customStart, customEnd);
        byte[] bytes = csvData.getBytes(StandardCharsets.UTF_8);

        setCorsHeaders(exchange);
        exchange.getResponseHeaders().set("Content-Type", "text/csv; charset=UTF-8");
        exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"vaultx-analytics-report.csv\"");
        exchange.sendResponseHeaders(200, bytes.length);

        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private Map<String, String> parseQueryParams(String query) {
        Map<String, String> map = new HashMap<>();
        if (query == null || query.trim().isEmpty()) {
            return map;
        }
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                try {
                    String k = java.net.URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
                    String v = java.net.URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
                    map.put(k, v);
                } catch (Exception ignored) {
                    map.put(kv[0], kv[1]);
                }
            } else if (kv.length == 1) {
                map.put(kv[0], "");
            }
        }
        return map;
    }
}
