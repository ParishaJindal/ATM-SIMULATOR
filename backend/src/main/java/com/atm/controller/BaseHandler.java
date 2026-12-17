package com.atm.controller;

import com.atm.exception.UnauthorizedException;
import com.atm.util.JsonUtil;
import com.atm.util.SessionManager;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Base HTTP Handler providing common REST utilities, CORS support,
 * session extraction, request body reading, and JSON serialization.
 */
public abstract class BaseHandler implements HttpHandler {

    protected void handleOptions(HttpExchange exchange) throws IOException {
        setCorsHeaders(exchange);
        exchange.sendResponseHeaders(204, -1);
        exchange.close();
    }

    protected void setCorsHeaders(HttpExchange exchange) {
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (origin != null && !origin.trim().isEmpty()) {
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin", origin);
        } else {
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        }
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS, PUT, DELETE");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Requested-With, X-Session-ID");
        exchange.getResponseHeaders().set("Access-Control-Expose-Headers", "Content-Disposition");
        exchange.getResponseHeaders().set("Access-Control-Allow-Credentials", "true");
    }

    protected String readRequestBody(HttpExchange exchange) throws IOException {
        try (InputStream in = exchange.getRequestBody();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toString(StandardCharsets.UTF_8);
        }
    }

    protected SessionManager.Session requireAuthentication(HttpExchange exchange) throws UnauthorizedException {
        String cookieHeader = exchange.getRequestHeaders().getFirst("Cookie");
        String sessionId = SessionManager.extractSessionIdFromCookie(cookieHeader);

        // Also check Authorization header as fallback if present
        if (sessionId == null) {
            String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                sessionId = authHeader.substring(7).trim();
            }
        }

        if (sessionId == null) {
            throw new UnauthorizedException("Session cookie missing or expired. Please login again.");
        }

        Optional<SessionManager.Session> sessionOpt = SessionManager.getSession(sessionId);
        if (sessionOpt.isEmpty()) {
            throw new UnauthorizedException("Session expired or invalid. Please login again.");
        }

        return sessionOpt.get();
    }

    protected void sendJsonResponse(HttpExchange exchange, int statusCode, Object data) throws IOException {
        sendJsonResponse(exchange, statusCode, data, null);
    }

    protected void sendJsonResponse(HttpExchange exchange, int statusCode, Object data, String setCookieHeader) throws IOException {
        setCorsHeaders(exchange);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-cache, no-store, must-revalidate");

        if (setCookieHeader != null) {
            exchange.getResponseHeaders().set("Set-Cookie", setCookieHeader);
        }

        String json = JsonUtil.toJson(data);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);

        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
            os.flush();
        }
    }

    protected void sendTextResponse(HttpExchange exchange, int statusCode, String content, String contentType, String disposition) throws IOException {
        setCorsHeaders(exchange);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        if (disposition != null) {
            exchange.getResponseHeaders().set("Content-Disposition", disposition);
        }

        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
            os.flush();
        }
    }
}

