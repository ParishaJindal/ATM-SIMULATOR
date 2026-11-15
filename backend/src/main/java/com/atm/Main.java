package com.atm;

import com.atm.controller.AccountHandler;
import com.atm.controller.AuthHandler;
import com.atm.controller.StaticFileHandler;
import com.atm.controller.TransactionHandler;
import com.atm.database.DatabaseConnection;
import com.sun.net.httpserver.HttpServer;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;
import java.util.logging.Logger;

/**
 * Main application entry point for the ATM Simulation System.
 * Course: Programming in Java (25CSE0202)
 *
 * Demonstrates: Java Built-in HttpServer, Thread Pooling (ExecutorService),
 * Modular Routing, Server Lifecycle, and Graceful Shutdown.
 */
public class Main {

    private static final Logger LOGGER = Logger.getLogger(Main.class.getName());
    public static final int DEFAULT_PORT = 8080;

    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        String portEnv = System.getenv("PORT");
        if (portEnv != null) {
            try {
                port = Integer.parseInt(portEnv);
            } catch (NumberFormatException ignored) {}
        }

        printBanner(port);

        // 1. Initialize persistent database connection and tables
        System.out.println("[1/4] Initializing database layer...");
        DatabaseConnection.initializeDatabase();

        // 2. Configure HTTP Server
        System.out.println("[2/4] Initializing Java Core HttpServer on port " + port + "...");
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

            // 3. Register REST API Controllers
            System.out.println("[3/4] Registering REST API endpoints and static file routes...");
            AuthHandler authHandler = new AuthHandler();
            AccountHandler accountHandler = new AccountHandler();
            TransactionHandler transactionHandler = new TransactionHandler();
            com.atm.controller.UserProfileHandler userProfileHandler = new com.atm.controller.UserProfileHandler();
            com.atm.controller.TransferHandler transferHandler = new com.atm.controller.TransferHandler();
            com.atm.controller.PinChangeHandler pinChangeHandler = new com.atm.controller.PinChangeHandler();
            com.atm.controller.AnalyticsHandler analyticsHandler = new com.atm.controller.AnalyticsHandler();
            com.atm.controller.SecurityCenterHandler securityCenterHandler = new com.atm.controller.SecurityCenterHandler();
            com.atm.controller.ReceiptHandler receiptHandler = new com.atm.controller.ReceiptHandler();
            com.atm.controller.CurrencyHandler currencyHandler = new com.atm.controller.CurrencyHandler();

            server.createContext("/api/auth", authHandler);
            server.createContext("/api/account", accountHandler);
            server.createContext("/api/transactions", transactionHandler);
            server.createContext("/api/user", userProfileHandler);
            server.createContext("/api/transfers", transferHandler);
            server.createContext("/api/account/change-pin", pinChangeHandler);
            server.createContext("/api/analytics", analyticsHandler);
            server.createContext("/api/security", securityCenterHandler);
            server.createContext("/api/receipts", receiptHandler);
            server.createContext("/api/currency", currencyHandler);

            // Determine frontend assets directory
            String frontendPath = resolveFrontendPath();
            server.createContext("/", new StaticFileHandler(frontendPath));

            // Multithreaded request executor
            server.setExecutor(Executors.newFixedThreadPool(16));

            // 4. Start Server
            server.start();
            System.out.println("[4/4] ATM Simulation Server is successfully RUNNING!");
            System.out.println("----------------------------------------------------------------------");
            System.out.println("  Access Web Application : http://localhost:" + port);
            System.out.println("  Active Database Engine : " + (DatabaseConnection.isFallbackMode() ? "Embedded SQLite (Persistent)" : "MySQL (atm_simulation)"));
            System.out.println("  Database URL           : " + DatabaseConnection.getActiveUrl());
            System.out.println("----------------------------------------------------------------------");
            System.out.println("  DEMO TEST ACCOUNTS READY FOR LOGIN:");
              System.out.println("  1. Account: 100123456789  |  PIN: 1234  |  Holder: Alice Johnson   (₹5,000.00)");
              System.out.println("  2. Account: 100987654321  |  PIN: 4321  |  Holder: Bob Smith       (₹12,500.50)");
              System.out.println("  3. Account: 100555666777  |  PIN: 9999  |  Holder: Charlie Davis   (₹250.00)");
            System.out.println("----------------------------------------------------------------------");
            System.out.println("  Press Ctrl+C to stop the server gracefully.\n");

            // Graceful shutdown hook
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                System.out.println("\nShutting down ATM Simulation Server...");
                server.stop(1);
                System.out.println("Server terminated cleanly.");
            }));

        } catch (IOException e) {
            System.err.println("Fatal error starting HTTP server: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static String resolveFrontendPath() {
        File dir = new File("frontend");
        if (dir.exists() && dir.isDirectory()) {
            return dir.getAbsolutePath();
        }
        File parentDir = new File("../frontend");
        if (parentDir.exists() && parentDir.isDirectory()) {
            return parentDir.getAbsolutePath();
        }
        return "frontend";
    }

    private static void printBanner(int port) {
        System.out.println("""
            ======================================================================
             __     __            _ _  __   __
             \\ \\   / /           | | | \\ \\ / /
              \\ \\_/ /_ _ _   _ | | |_ \\ V / 
               \\   / _` | | | | | __| > <  
                | | (_| | |_| | | |_ / . \\ 
                |_|\\__,_|\\__,_|_|\\__/_/ \\_\\
                                  S Y S T E M
            ----------------------------------------------------------------------
             VaultX - ATM Simulation System
             Course: Programming in Java (25CSE0202)
             Architecture: Core Java Built-in HttpServer + JDBC + Vanilla Web
            ======================================================================
            """);
    }
}

