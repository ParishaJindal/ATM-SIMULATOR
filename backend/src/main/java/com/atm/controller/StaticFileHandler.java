package com.atm.controller;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Static file server serving frontend HTML, CSS, and vanilla JavaScript files.
 * Demonstrates: File I/O, NIO Path manipulation, Security (Path Traversal Protection),
 * and Content-Type negotiation.
 */
public class StaticFileHandler implements HttpHandler {

    private static final Logger LOGGER = Logger.getLogger(StaticFileHandler.class.getName());
    private final File baseDir;
    private static final Map<String, String> MIME_TYPES = new HashMap<>();

    static {
        MIME_TYPES.put("html", "text/html; charset=UTF-8");
        MIME_TYPES.put("htm", "text/html; charset=UTF-8");
        MIME_TYPES.put("css", "text/css; charset=UTF-8");
        MIME_TYPES.put("js", "application/javascript; charset=UTF-8");
        MIME_TYPES.put("json", "application/json; charset=UTF-8");
        MIME_TYPES.put("png", "image/png");
        MIME_TYPES.put("jpg", "image/jpeg");
        MIME_TYPES.put("jpeg", "image/jpeg");
        MIME_TYPES.put("svg", "image/svg+xml");
        MIME_TYPES.put("ico", "image/x-icon");
        MIME_TYPES.put("txt", "text/plain; charset=UTF-8");
    }

    public StaticFileHandler(String frontendDirPath) {
        // Look for frontend directory in current working directory or relative
        File dir = new File(frontendDirPath);
        if (!dir.exists()) {
            // Check parent or relative directory
            File parentDir = new File("frontend");
            if (parentDir.exists()) {
                dir = parentDir;
            } else {
                File nestedDir = new File("../frontend");
                if (nestedDir.exists()) {
                    dir = nestedDir;
                }
            }
        }
        this.baseDir = dir;
        LOGGER.info("Static file server initialized with base directory: " + this.baseDir.getAbsolutePath());
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String requestPath = exchange.getRequestURI().getPath();

        // Default route to index.html
        if (requestPath == null || requestPath.equals("/") || requestPath.isEmpty()) {
            requestPath = "/index.html";
        }

        // Clean leading slash
        if (requestPath.startsWith("/")) {
            requestPath = requestPath.substring(1);
        }

        // Prevent directory traversal attacks
        Path targetPath = Paths.get(baseDir.getAbsolutePath(), requestPath).normalize();
        if (!targetPath.startsWith(baseDir.toPath().normalize())) {
            sendError(exchange, 403, "Access Denied: Forbidden path traversal attempt.");
            return;
        }

        File targetFile = targetPath.toFile();
        if (!targetFile.exists() || targetFile.isDirectory()) {
            sendError(exchange, 404, "404 Not Found: " + requestPath);
            return;
        }

        String extension = getFileExtension(targetFile.getName());
        String contentType = MIME_TYPES.getOrDefault(extension.toLowerCase(), "application/octet-stream");

        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");

        long length = targetFile.length();
        exchange.sendResponseHeaders(200, length);

        try (FileInputStream fis = new FileInputStream(targetFile);
             OutputStream os = exchange.getResponseBody()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = fis.read(buffer)) != -1) {
                os.write(buffer, 0, read);
            }
            os.flush();
        }
    }

    private void sendError(HttpExchange exchange, int statusCode, String message) throws IOException {
        byte[] bytes = message.getBytes();
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private String getFileExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        return (idx > 0 && idx < filename.length() - 1) ? filename.substring(idx + 1) : "";
    }
}

