package com.atm.controller;

import com.atm.exception.AtmException;
import com.atm.exception.ReceiptNotFoundException;
import com.atm.exception.UnauthorizedException;
import com.atm.model.Receipt;
import com.atm.service.ReceiptService;
import com.atm.util.JsonUtil;
import com.atm.util.SessionManager;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST Controller for digital ATM receipts:
 * - GET /api/receipts/{referenceNumber} -> retrieves official receipt for specific transaction
 * - GET /api/receipts -> retrieves recent receipts for authenticated user
 */
public class ReceiptHandler extends BaseHandler {

    private final ReceiptService receiptService;

    public ReceiptHandler() {
        this.receiptService = new ReceiptService();
    }

    public ReceiptHandler(ReceiptService receiptService) {
        this.receiptService = receiptService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            handleOptions(exchange);
            return;
        }

        if (!"GET".equalsIgnoreCase(method)) {
            sendJsonResponse(exchange, 405, JsonUtil.createErrorResponse("Method Not Allowed", 405));
            return;
        }

        try {
            SessionManager.Session session = requireAuthentication(exchange);
            Long accountId = session.getAccountId();

            URI uri = exchange.getRequestURI();
            String path = uri.getPath();

            // Extract reference number from path if present: /api/receipts/{ref}
            String contextPath = "/api/receipts";
            String subPath = "";
            if (path.length() > contextPath.length()) {
                subPath = path.substring(contextPath.length());
            }

            if (subPath.startsWith("/")) {
                subPath = subPath.substring(1).trim();
            }

            if (!subPath.isEmpty()) {
                // Specific receipt lookup: /api/receipts/{referenceNumber}
                String ref = URLDecoder.decode(subPath, StandardCharsets.UTF_8).trim();
                handleGetSingleReceipt(exchange, ref, accountId);
            } else {
                // List of recent receipts: /api/receipts
                handleGetRecentReceipts(exchange, accountId);
            }

        } catch (UnauthorizedException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (ReceiptNotFoundException e) {
            sendJsonResponse(exchange, 404, JsonUtil.createErrorResponse(e.getMessage(), 404));
        } catch (AtmException e) {
            sendJsonResponse(exchange, e.getStatusCode(), JsonUtil.createErrorResponse(e.getMessage(), e.getStatusCode()));
        } catch (Exception e) {
            e.printStackTrace();
            sendJsonResponse(exchange, 500, JsonUtil.createErrorResponse("Internal Server Error processing receipt request", 500));
        }
    }

    private void handleGetSingleReceipt(HttpExchange exchange, String referenceNumber, Long accountId)
            throws IOException, SQLException, AtmException {

        Receipt receipt = receiptService.getReceipt(referenceNumber, accountId);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("receipt", receipt);

        sendJsonResponse(exchange, 200, response);
    }

    private void handleGetRecentReceipts(HttpExchange exchange, Long accountId)
            throws IOException, SQLException {

        List<Receipt> receipts = receiptService.getRecentReceipts(accountId, 20);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("receipts", receipts);
        response.put("total", receipts.size());

        sendJsonResponse(exchange, 200, response);
    }
}

