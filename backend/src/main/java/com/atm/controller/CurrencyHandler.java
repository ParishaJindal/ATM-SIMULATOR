package com.atm.controller;

import com.atm.exception.AtmException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.User;
import com.atm.repository.UserRepository;
import com.atm.service.ExchangeRateService;
import com.atm.util.JsonUtil;
import com.atm.util.SessionManager;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.URI;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Controller handling currency exchange rate queries and user currency preferences.
 * Endpoints:
 * - GET  /api/currency/rates
 * - GET  /api/currency/preference
 * - POST /api/currency/preference
 * - PUT  /api/currency/preference
 */
public class CurrencyHandler extends BaseHandler {

    private final ExchangeRateService exchangeRateService;
    private final UserRepository userRepository;

    public CurrencyHandler() {
        this.exchangeRateService = new ExchangeRateService();
        this.userRepository = new UserRepository();
    }

    public CurrencyHandler(ExchangeRateService exchangeRateService, UserRepository userRepository) {
        this.exchangeRateService = exchangeRateService;
        this.userRepository = userRepository;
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

        try {
            if ("GET".equals(method)) {
                if (path.endsWith("/rates") || path.endsWith("/rates/")) {
                    handleGetRates(exchange);
                } else if (path.endsWith("/preference") || path.endsWith("/preference/")) {
                    handleGetPreference(exchange);
                } else {
                    // Default to returning rates
                    handleGetRates(exchange);
                }
            } else if ("POST".equals(method) || "PUT".equals(method)) {
                if (path.endsWith("/preference") || path.endsWith("/preference/")) {
                    handleUpdatePreference(exchange);
                } else {
                    sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse("Endpoint not found", 404));
                }
            } else {
                sendJsonResponse(exchange, 405, JsonUtil.createErrorResponse("Method Not Allowed", 405));
            }
        } catch (UnauthorizedException e) {
            sendJsonResponse(exchange, 401, JsonUtil.createErrorResponse(e.getMessage(), 401));
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (Exception ex) {
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Internal Server Error: " + ex.getMessage(), 500));
        }
    }

    private void handleGetRates(HttpExchange exchange) throws IOException {
        Map<String, Object> meta = exchangeRateService.getRateMetadata();
        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Exchange rates retrieved successfully", meta));
    }

    private void handleGetPreference(HttpExchange exchange) throws IOException, SQLException, UnauthorizedException {
        SessionManager.Session session = requireAuthentication(exchange);
        Long userId = session.getUserId();

        String preferred = "INR";
        if (userId != null) {
            Optional<User> userOpt = userRepository.findById(userId);
            if (userOpt.isPresent() && userOpt.get().getPreferredCurrency() != null) {
                preferred = userOpt.get().getPreferredCurrency();
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("baseCurrency", "INR");
        data.put("preferredCurrency", preferred);

        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("User currency preference retrieved", data));
    }

    private void handleUpdatePreference(HttpExchange exchange) throws IOException, SQLException, UnauthorizedException, AtmException {
        SessionManager.Session session = requireAuthentication(exchange);
        Long userId = session.getUserId();

        String body = readRequestBody(exchange);
        Map<String, Object> req = JsonUtil.parseJsonObject(body);
        String currency = (String) req.get("currency");
        if (currency == null || currency.isBlank()) {
            currency = (String) req.get("preferredCurrency");
        }

        if (currency == null || currency.isBlank()) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("Field 'currency' is required.", 400));
            return;
        }

        String clean = currency.trim().toUpperCase();
        if (!clean.equals("INR") && !clean.equals("USD") && !clean.equals("EUR") && !clean.equals("GBP")) {
            sendJsonResponse(exchange, 400, JsonUtil.createErrorResponse("Unsupported currency '" + clean + "'. Supported currencies are INR, USD, EUR, GBP.", 400));
            return;
        }

        if (userId != null) {
            userRepository.updatePreferredCurrency(userId, clean);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("baseCurrency", "INR");
        data.put("preferredCurrency", clean);

        sendJsonResponse(exchange, 200, JsonUtil.createSuccessResponse("Display currency updated to " + clean, data));
    }
}

