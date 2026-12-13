package com.atm.database;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Database Connection Manager implementing JDBC best practices.
 * Demonstrates: DriverManager, Connection, Statement, ResultSet, Transactions (commit/rollback),
 * try-with-resources, Singleton/Factory pattern, and intelligent fallback for bulletproof lab execution.
 */
public class DatabaseConnection {

    private static final Logger LOGGER = Logger.getLogger(DatabaseConnection.class.getName());
    private static final Properties config = new Properties();

    private static String activeDriver;
    private static String activeUrl;
    private static String activeUser;
    private static String activePassword;
    private static boolean isFallbackMode = false;
    private static volatile boolean isInitialized = false;

    static {
        loadConfiguration();
    }

    private static void loadConfiguration() {
        try (InputStream in = DatabaseConnection.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (in != null) {
                config.load(in);
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to load application.properties, using system defaults", e);
        }

        // Support environment variable overrides
        String envUrl = System.getenv("DB_URL");
        String envUser = System.getenv("DB_USER");
        String envPass = System.getenv("DB_PASSWORD");

        activeDriver = config.getProperty("db.driver", "com.mysql.cj.jdbc.Driver");
        activeUrl = (envUrl != null) ? envUrl : config.getProperty("db.url", "jdbc:mysql://localhost:3306/atm_simulation?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&createDatabaseIfNotExist=true");
        activeUser = (envUser != null) ? envUser : config.getProperty("db.user", "root");
        activePassword = (envPass != null) ? envPass : config.getProperty("db.password", "root");
    }

    /**
     * Obtains a JDBC Connection.
     * Demonstrates: DriverManager.getConnection, Connection handling.
     *
     * @return Open SQL Connection
     * @throws SQLException If connection establishment fails.
     */
    public static synchronized Connection getConnection() throws SQLException {
        if (!isInitialized) {
            initializeDatabase();
        }

        try {
            if (isFallbackMode) {
                return DriverManager.getConnection(activeUrl);
            }
            return DriverManager.getConnection(activeUrl, activeUser, activePassword);
        } catch (SQLException e) {
            // If primary MySQL fails at runtime, attempt emergency fallback
            if (!isFallbackMode) {
                LOGGER.log(Level.WARNING, "MySQL connection lost or unreachable. Activating local persistent SQLite engine.");
                activateFallbackMode();
                return DriverManager.getConnection(activeUrl);
            }
            throw e;
        }
    }

    /**
     * Initializes database tables and seed data if not yet present.
     */
    public static synchronized void initializeDatabase() {
        if (isInitialized) return;

        // Try MySQL first
        try {
            Class.forName(activeDriver);
            LOGGER.info("Attempting to connect to primary MySQL database at: " + activeUrl);
            try (Connection conn = DriverManager.getConnection(activeUrl, activeUser, activePassword)) {
                LOGGER.info("Successfully connected to MySQL database!");
                verifyAndSeedTables(conn, false);
                isInitialized = true;
                return;
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Primary MySQL connection failed (" + e.getMessage() + "). Falling back to embedded SQLite storage for seamless operation.");
        }

        // Activate Fallback SQLite mode
        activateFallbackMode();
        try (Connection conn = DriverManager.getConnection(activeUrl)) {
            verifyAndSeedTables(conn, true);
            isInitialized = true;
            LOGGER.info("Embedded persistent database initialized successfully!");
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Fatal error initializing persistent storage", e);
        }
    }

    private static void activateFallbackMode() {
        isFallbackMode = true;
        activeDriver = "org.sqlite.JDBC";
        activeUrl = config.getProperty("db.fallback.url", "jdbc:sqlite:atm_simulation_local.db");
        activeUser = null;
        activePassword = null;
        try {
            Class.forName(activeDriver);
        } catch (ClassNotFoundException ex) {
            LOGGER.log(Level.SEVERE, "SQLite driver not found on classpath", ex);
        }
    }

    /**
     * Ensures tables exist and creates them if needed.
     */
    private static void verifyAndSeedTables(Connection conn, boolean isSqlite) {
        try (Statement stmt = conn.createStatement()) {
            if (isSqlite) {
                // SQLite table creation
                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS users (
                        user_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        full_name TEXT NOT NULL,
                        email TEXT NOT NULL UNIQUE,
                        password_hash TEXT NOT NULL,
                        email_verified INTEGER NOT NULL DEFAULT 0,
                        phone TEXT DEFAULT NULL,
                        address TEXT DEFAULT NULL,
                        preferred_currency TEXT NOT NULL DEFAULT 'INR',
                        created_at TEXT DEFAULT (datetime('now')),
                        updated_at TEXT DEFAULT (datetime('now'))
                    );
                """);

                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN phone TEXT DEFAULT NULL;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN address TEXT DEFAULT NULL;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN preferred_currency TEXT NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN phone_verified INTEGER NOT NULL DEFAULT 0;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN sms_alerts_enabled INTEGER NOT NULL DEFAULT 1;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN sms_deposit_alerts INTEGER NOT NULL DEFAULT 1;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN sms_withdrawal_alerts INTEGER NOT NULL DEFAULT 1;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN sms_transfer_alerts INTEGER NOT NULL DEFAULT 1;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN sms_transfer_otp_required INTEGER NOT NULL DEFAULT 0;");
                } catch (SQLException ignored) {}

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS mobile_otps (
                        otp_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NULL,
                        phone_number TEXT NOT NULL,
                        otp_hash TEXT NOT NULL,
                        purpose TEXT NOT NULL,
                        reference_id TEXT NULL,
                        expires_at TEXT NOT NULL,
                        attempts INTEGER NOT NULL DEFAULT 0,
                        max_attempts INTEGER NOT NULL DEFAULT 3,
                        resend_count INTEGER NOT NULL DEFAULT 0,
                        last_sent_at TEXT DEFAULT (datetime('now')),
                        verified_at TEXT DEFAULT NULL,
                        created_at TEXT DEFAULT (datetime('now'))
                    );
                """);
                try {
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_mobile_otps_phone_purpose ON mobile_otps(phone_number, purpose);");
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_mobile_otps_user ON mobile_otps(user_id);");
                } catch (SQLException ignored) {}

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS sms_notifications (
                        notification_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NULL,
                        phone_number TEXT NOT NULL,
                        message TEXT NOT NULL,
                        notification_type TEXT NOT NULL,
                        reference_id TEXT NULL,
                        status TEXT NOT NULL DEFAULT 'PENDING',
                        provider TEXT NOT NULL DEFAULT 'MOCK',
                        provider_msg_id TEXT NULL,
                        error_message TEXT NULL,
                        retry_count INTEGER NOT NULL DEFAULT 0,
                        created_at TEXT DEFAULT (datetime('now')),
                        sent_at TEXT DEFAULT NULL
                    );
                """);
                try {
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_sms_notif_user ON sms_notifications(user_id);");
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_sms_notif_ref ON sms_notifications(reference_id);");
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_sms_notif_status ON sms_notifications(status);");
                } catch (SQLException ignored) {}

                try {
                    stmt.execute("UPDATE users SET phone = '+919876543210', phone_verified = 1 WHERE user_id = 1 AND (phone IS NULL OR phone = '');");
                    stmt.execute("UPDATE users SET phone = '+919876543211', phone_verified = 1 WHERE user_id = 2 AND (phone IS NULL OR phone = '');");
                    stmt.execute("UPDATE users SET phone = '+919876543212', phone_verified = 1 WHERE user_id = 3 AND (phone IS NULL OR phone = '');");
                } catch (SQLException ignored) {}

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS otp_verifications (
                        verification_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NULL,
                        email TEXT NOT NULL,
                        otp_hash TEXT NOT NULL,
                        purpose TEXT NOT NULL,
                        expires_at TEXT NOT NULL,
                        attempts INTEGER NOT NULL DEFAULT 0,
                        resend_count INTEGER NOT NULL DEFAULT 0,
                        last_sent_at TEXT DEFAULT (datetime('now')),
                        used_at TEXT DEFAULT NULL,
                        created_at TEXT DEFAULT (datetime('now'))
                    );
                """);

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS sessions (
                        session_id_hash TEXT PRIMARY KEY,
                        user_id INTEGER NULL,
                        account_id INTEGER NULL,
                        expires_at TEXT NOT NULL,
                        created_at TEXT DEFAULT (datetime('now')),
                        revoked_at TEXT DEFAULT NULL
                    );
                """);

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS accounts (
                        account_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        account_number TEXT NOT NULL UNIQUE,
                        holder_name TEXT NOT NULL,
                        pin_hash TEXT NOT NULL,
                        balance NUMERIC NOT NULL DEFAULT 0.00,
                        account_status TEXT NOT NULL DEFAULT 'ACTIVE',
                        failed_attempts INTEGER NOT NULL DEFAULT 0,
                        locked_until TEXT DEFAULT NULL,
                        base_currency TEXT NOT NULL DEFAULT 'INR',
                        created_at TEXT DEFAULT (datetime('now')),
                        user_id INTEGER DEFAULT NULL
                    );
                """);

                // Currency migrations for SQLite
                try {
                    stmt.execute("ALTER TABLE accounts ADD COLUMN base_currency TEXT NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN preferred_currency TEXT NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE transactions ADD COLUMN currency TEXT NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE transfers ADD COLUMN currency TEXT NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("UPDATE accounts SET base_currency = 'INR' WHERE base_currency IS NULL OR base_currency = '';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("UPDATE users SET preferred_currency = 'INR' WHERE preferred_currency IS NULL OR preferred_currency = '';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("UPDATE transactions SET currency = 'INR' WHERE currency IS NULL OR currency = '';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("UPDATE transfers SET currency = 'INR' WHERE currency IS NULL OR currency = '';");
                } catch (SQLException ignored) {}

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS transactions (
                        transaction_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        account_id INTEGER NOT NULL,
                        transaction_type TEXT NOT NULL,
                        amount NUMERIC NOT NULL,
                        balance_after NUMERIC NOT NULL,
                        status TEXT NOT NULL DEFAULT 'SUCCESS',
                        currency TEXT NOT NULL DEFAULT 'INR',
                        reference_number TEXT UNIQUE,
                        created_at TEXT DEFAULT (datetime('now')),
                        FOREIGN KEY (account_id) REFERENCES accounts(account_id) ON DELETE CASCADE
                    );
                """);
                try {
                    stmt.execute("ALTER TABLE transactions ADD COLUMN reference_number TEXT DEFAULT NULL;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE transactions ADD COLUMN currency TEXT NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("CREATE UNIQUE INDEX IF NOT EXISTS idx_transactions_ref ON transactions(reference_number);");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("""
                        UPDATE transactions 
                        SET reference_number = 'VX-' || strftime('%Y%m%d', COALESCE(created_at, datetime('now'))) || '-' || printf('%06d', transaction_id)
                        WHERE reference_number IS NULL OR reference_number = '';
                    """);
                } catch (SQLException ignored) {}

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS transfers (
                        transfer_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        reference_number TEXT NOT NULL UNIQUE,
                        sender_account_id INTEGER NOT NULL,
                        recipient_account_id INTEGER NOT NULL,
                        amount NUMERIC NOT NULL,
                        transfer_note TEXT DEFAULT NULL,
                        status TEXT NOT NULL DEFAULT 'COMPLETED',
                        currency TEXT NOT NULL DEFAULT 'INR',
                        idempotency_key TEXT UNIQUE,
                        created_at TEXT DEFAULT (datetime('now')),
                        FOREIGN KEY (sender_account_id) REFERENCES accounts(account_id) ON DELETE CASCADE,
                        FOREIGN KEY (recipient_account_id) REFERENCES accounts(account_id) ON DELETE CASCADE
                    );
                """);
                try {
                    stmt.execute("ALTER TABLE transfers ADD COLUMN currency TEXT NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_transfers_sender ON transfers(sender_account_id);");
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_transfers_recipient ON transfers(recipient_account_id);");
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_transfers_ref ON transfers(reference_number);");
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_transfers_idempotency ON transfers(idempotency_key);");
                } catch (SQLException ignored) {}

                // Security Center Tables (SQLite)
                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS login_activity (
                        activity_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NULL,
                        account_id INTEGER NULL,
                        event_type TEXT NOT NULL,
                        event_time TEXT DEFAULT (datetime('now')),
                        browser_info TEXT DEFAULT NULL,
                        device_info TEXT DEFAULT NULL,
                        ip_address TEXT DEFAULT NULL,
                        outcome TEXT NOT NULL
                    );
                """);

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS security_events (
                        event_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NOT NULL,
                        event_type TEXT NOT NULL,
                        event_description TEXT NOT NULL,
                        device_info TEXT DEFAULT NULL,
                        created_at TEXT DEFAULT (datetime('now'))
                    );
                """);

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS user_sessions (
                        session_id TEXT PRIMARY KEY,
                        public_id TEXT NOT NULL UNIQUE,
                        user_id INTEGER NOT NULL,
                        account_id INTEGER NULL,
                        device_info TEXT DEFAULT NULL,
                        ip_address TEXT DEFAULT NULL,
                        created_at TEXT DEFAULT (datetime('now')),
                        last_activity_at TEXT DEFAULT (datetime('now')),
                        expires_at TEXT NOT NULL,
                        is_revoked INTEGER NOT NULL DEFAULT 0,
                        pin_failed_attempts INTEGER NOT NULL DEFAULT 0
                    );
                """);
                try {
                    stmt.execute("ALTER TABLE user_sessions ADD COLUMN pin_failed_attempts INTEGER NOT NULL DEFAULT 0;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_login_act_user ON login_activity(user_id);");
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_sec_events_user ON security_events(user_id);");
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_user_sessions_user ON user_sessions(user_id);");
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_user_sessions_pub ON user_sessions(public_id);");
                } catch (SQLException ignored) {}

                // Check if demo accounts exist
                try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM accounts")) {
                    if (rs.next() && rs.getInt(1) == 0) {
                        LOGGER.info("Seeding initial demo accounts into SQLite storage...");
                        stmt.execute("""
                            INSERT INTO accounts (account_number, holder_name, pin_hash, balance, account_status, failed_attempts, base_currency)
                            VALUES 
                            ('100123456789', 'Alice Johnson', 'e7b91d24f0c8a6358123456789abcdef:7549fedfdc15f6ded75d3a248377a125040d9fd6aa88110ed16c7b923efa34fc', 5000.00, 'ACTIVE', 0, 'INR'),
                            ('100987654321', 'Bob Smith', 'e7b91d24f0c8a6358123456789abcdef:d1a02d3334a2bb8819e8bbc288f5663344c12d6f9aa7dd74a9d694562b6eaba7', 12500.50, 'ACTIVE', 0, 'INR'),
                            ('100555666777', 'Charlie Davis', 'e7b91d24f0c8a6358123456789abcdef:a95495ffd6d2fab43236f1d19bb8e529efe335c84bc5074ffd5c594fb74801d0', 250.00, 'ACTIVE', 0, 'INR');
                        """);

                        stmt.execute("""
                            INSERT INTO transactions (account_id, transaction_type, amount, balance_after, status)
                            VALUES 
                            (1, 'DEPOSIT', 3000.00, 3000.00, 'SUCCESS'),
                            (1, 'DEPOSIT', 2500.00, 5500.00, 'SUCCESS'),
                            (1, 'WITHDRAWAL', 500.00, 5000.00, 'SUCCESS'),
                            (2, 'DEPOSIT', 15000.00, 15000.00, 'SUCCESS'),
                            (2, 'WITHDRAWAL', 2499.50, 12500.50, 'SUCCESS');
                        """);
                    }
                }

                // Check if demo users exist
                try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM users")) {
                    if (rs.next() && rs.getInt(1) == 0) {
                        LOGGER.info("Seeding initial demo users into SQLite storage...");
                        // PBKDF2 hash of 'VaultX@2026'
                        String defaultDemoPassHash = com.atm.util.PasswordHasher.hashPassword("VaultX@2026");
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO users (user_id, full_name, email, password_hash, email_verified) VALUES (?, ?, ?, ?, 1)")) {
                            ps.setLong(1, 1L);
                            ps.setString(2, "Alice Johnson");
                            ps.setString(3, "alice@vaultx.bank");
                            ps.setString(4, defaultDemoPassHash);
                            ps.executeUpdate();

                            ps.setLong(1, 2L);
                            ps.setString(2, "Bob Smith");
                            ps.setString(3, "bob@vaultx.bank");
                            ps.setString(4, defaultDemoPassHash);
                            ps.executeUpdate();

                            ps.setLong(1, 3L);
                            ps.setString(2, "Charlie Davis");
                            ps.setString(3, "charlie@vaultx.bank");
                            ps.setString(4, defaultDemoPassHash);
                            ps.executeUpdate();
                        }
                        // Link users to accounts
                        stmt.execute("UPDATE accounts SET user_id = 1 WHERE account_id = 1;");
                        stmt.execute("UPDATE accounts SET user_id = 2 WHERE account_id = 2;");
                        stmt.execute("UPDATE accounts SET user_id = 3 WHERE account_id = 3;");
                    }
                }

                // Ensure all users have active linked bank accounts
                try {
                    try (ResultSet rsUsers = stmt.executeQuery("SELECT user_id, full_name FROM users WHERE user_id NOT IN (SELECT DISTINCT user_id FROM accounts WHERE user_id IS NOT NULL)")) {
                        while (rsUsers.next()) {
                            long missingUserId = rsUsers.getLong("user_id");
                            String missingName = rsUsers.getString("full_name");
                            String defPinHash = com.atm.util.PasswordHasher.hashPin("1234");
                            String defAccNum = "100" + String.format("%09d", 800000000L + missingUserId);
                            try (PreparedStatement psAcc = conn.prepareStatement(
                                    "INSERT INTO accounts (account_number, holder_name, pin_hash, balance, account_status, failed_attempts, user_id, base_currency) VALUES (?, ?, ?, 1000.00, 'ACTIVE', 0, ?, 'INR')")) {
                                psAcc.setString(1, defAccNum);
                                psAcc.setString(2, missingName);
                                psAcc.setString(3, defPinHash);
                                psAcc.setLong(4, missingUserId);
                                psAcc.executeUpdate();
                            }
                        }
                    }
                } catch (Exception ignored) {}

            } else {
                // MySQL table creation
                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS users (
                        user_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        full_name VARCHAR(100) NOT NULL,
                        email VARCHAR(150) NOT NULL UNIQUE,
                        password_hash VARCHAR(255) NOT NULL,
                        email_verified INT NOT NULL DEFAULT 0,
                        phone VARCHAR(30) DEFAULT NULL,
                        address VARCHAR(255) DEFAULT NULL,
                        preferred_currency VARCHAR(3) NOT NULL DEFAULT 'INR',
                        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN phone VARCHAR(30) DEFAULT NULL;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN address VARCHAR(255) DEFAULT NULL;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN preferred_currency VARCHAR(3) NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN phone_verified INT NOT NULL DEFAULT 0;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN sms_alerts_enabled INT NOT NULL DEFAULT 1;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN sms_deposit_alerts INT NOT NULL DEFAULT 1;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN sms_withdrawal_alerts INT NOT NULL DEFAULT 1;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN sms_transfer_alerts INT NOT NULL DEFAULT 1;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN sms_transfer_otp_required INT NOT NULL DEFAULT 0;");
                } catch (SQLException ignored) {}

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS mobile_otps (
                        otp_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        user_id BIGINT NULL,
                        phone_number VARCHAR(30) NOT NULL,
                        otp_hash VARCHAR(255) NOT NULL,
                        purpose VARCHAR(50) NOT NULL,
                        reference_id VARCHAR(100) NULL,
                        expires_at TIMESTAMP NOT NULL,
                        attempts INT NOT NULL DEFAULT 0,
                        max_attempts INT NOT NULL DEFAULT 3,
                        resend_count INT NOT NULL DEFAULT 0,
                        last_sent_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        verified_at TIMESTAMP NULL DEFAULT NULL,
                        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        INDEX idx_mobile_otps_phone_purpose (phone_number, purpose),
                        INDEX idx_mobile_otps_user (user_id)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS sms_notifications (
                        notification_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        user_id BIGINT NULL,
                        phone_number VARCHAR(30) NOT NULL,
                        message TEXT NOT NULL,
                        notification_type VARCHAR(50) NOT NULL,
                        reference_id VARCHAR(100) NULL,
                        status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
                        provider VARCHAR(50) NOT NULL DEFAULT 'MOCK',
                        provider_msg_id VARCHAR(100) NULL,
                        error_message TEXT NULL,
                        retry_count INT NOT NULL DEFAULT 0,
                        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        sent_at TIMESTAMP NULL DEFAULT NULL,
                        INDEX idx_sms_notif_user (user_id),
                        INDEX idx_sms_notif_ref (reference_id),
                        INDEX idx_sms_notif_status (status)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                try {
                    stmt.execute("UPDATE users SET phone = '+919876543210', phone_verified = 1 WHERE user_id = 1 AND (phone IS NULL OR phone = '');");
                    stmt.execute("UPDATE users SET phone = '+919876543211', phone_verified = 1 WHERE user_id = 2 AND (phone IS NULL OR phone = '');");
                    stmt.execute("UPDATE users SET phone = '+919876543212', phone_verified = 1 WHERE user_id = 3 AND (phone IS NULL OR phone = '');");
                } catch (SQLException ignored) {}

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS otp_verifications (
                        verification_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        user_id BIGINT NULL,
                        email VARCHAR(150) NOT NULL,
                        otp_hash VARCHAR(255) NOT NULL,
                        purpose VARCHAR(50) NOT NULL,
                        expires_at TIMESTAMP NOT NULL,
                        attempts INT NOT NULL DEFAULT 0,
                        resend_count INT NOT NULL DEFAULT 0,
                        last_sent_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        used_at TIMESTAMP NULL DEFAULT NULL,
                        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        INDEX idx_otp_email_purpose (email, purpose),
                        INDEX idx_otp_expires_at (expires_at)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS sessions (
                        session_id_hash VARCHAR(255) PRIMARY KEY,
                        user_id BIGINT NULL,
                        account_id BIGINT NULL,
                        expires_at TIMESTAMP NOT NULL,
                        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        revoked_at TIMESTAMP NULL DEFAULT NULL,
                        INDEX idx_sessions_user_id (user_id),
                        INDEX idx_sessions_account_id (account_id)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS accounts (
                        account_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        account_number VARCHAR(20) NOT NULL UNIQUE,
                        holder_name VARCHAR(100) NOT NULL,
                        pin_hash VARCHAR(255) NOT NULL,
                        balance DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
                        account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
                        failed_attempts INT NOT NULL DEFAULT 0,
                        locked_until TIMESTAMP NULL DEFAULT NULL,
                        base_currency VARCHAR(3) NOT NULL DEFAULT 'INR',
                        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        user_id BIGINT NULL
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                // Currency migrations for MySQL
                try {
                    stmt.execute("ALTER TABLE accounts ADD COLUMN user_id BIGINT NULL;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE accounts ADD COLUMN base_currency VARCHAR(3) NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE users ADD COLUMN preferred_currency VARCHAR(3) NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE transactions ADD COLUMN currency VARCHAR(3) NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE transfers ADD COLUMN currency VARCHAR(3) NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("UPDATE accounts SET base_currency = 'INR' WHERE base_currency IS NULL OR base_currency = '';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("UPDATE users SET preferred_currency = 'INR' WHERE preferred_currency IS NULL OR preferred_currency = '';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("UPDATE transactions SET currency = 'INR' WHERE currency IS NULL OR currency = '';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("UPDATE transfers SET currency = 'INR' WHERE currency IS NULL OR currency = '';");
                } catch (SQLException ignored) {}

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS transactions (
                        transaction_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        account_id BIGINT NOT NULL,
                        transaction_type VARCHAR(20) NOT NULL,
                        amount DECIMAL(15, 2) NOT NULL,
                        balance_after DECIMAL(15, 2) NOT NULL,
                        status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
                        currency VARCHAR(3) NOT NULL DEFAULT 'INR',
                        reference_number VARCHAR(64) UNIQUE,
                        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        FOREIGN KEY (account_id) REFERENCES accounts(account_id) ON DELETE CASCADE
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);
                try {
                    stmt.execute("ALTER TABLE transactions ADD COLUMN reference_number VARCHAR(64) UNIQUE;");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("ALTER TABLE transactions ADD COLUMN currency VARCHAR(3) NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("CREATE UNIQUE INDEX idx_transactions_ref ON transactions(reference_number);");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("""
                        UPDATE transactions 
                        SET reference_number = CONCAT('VX-', DATE_FORMAT(COALESCE(created_at, NOW()), '%Y%m%d'), '-', LPAD(transaction_id, 6, '0'))
                        WHERE reference_number IS NULL OR reference_number = '';
                    """);
                } catch (SQLException ignored) {}

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS transfers (
                        transfer_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        reference_number VARCHAR(50) NOT NULL UNIQUE,
                        sender_account_id BIGINT NOT NULL,
                        recipient_account_id BIGINT NOT NULL,
                        amount DECIMAL(15, 2) NOT NULL,
                        transfer_note VARCHAR(255) DEFAULT NULL,
                        status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
                        currency VARCHAR(3) NOT NULL DEFAULT 'INR',
                        idempotency_key VARCHAR(100) UNIQUE,
                        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        FOREIGN KEY (sender_account_id) REFERENCES accounts(account_id) ON DELETE CASCADE,
                        FOREIGN KEY (recipient_account_id) REFERENCES accounts(account_id) ON DELETE CASCADE
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);
                try {
                    stmt.execute("ALTER TABLE transfers ADD COLUMN currency VARCHAR(3) NOT NULL DEFAULT 'INR';");
                } catch (SQLException ignored) {}
                try {
                    stmt.execute("CREATE INDEX idx_transfers_sender ON transfers(sender_account_id);");
                    stmt.execute("CREATE INDEX idx_transfers_recipient ON transfers(recipient_account_id);");
                    stmt.execute("CREATE INDEX idx_transfers_ref ON transfers(reference_number);");
                    stmt.execute("CREATE INDEX idx_transfers_idempotency ON transfers(idempotency_key);");
                } catch (SQLException ignored) {}

                // Security Center Tables (MySQL)
                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS login_activity (
                        activity_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        user_id BIGINT NULL,
                        account_id BIGINT NULL,
                        event_type VARCHAR(50) NOT NULL,
                        event_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        browser_info VARCHAR(255) DEFAULT NULL,
                        device_info VARCHAR(255) DEFAULT NULL,
                        ip_address VARCHAR(64) DEFAULT NULL,
                        outcome VARCHAR(50) NOT NULL,
                        INDEX idx_login_user_id (user_id),
                        INDEX idx_login_event_time (event_time)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS security_events (
                        event_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        user_id BIGINT NOT NULL,
                        event_type VARCHAR(50) NOT NULL,
                        event_description TEXT NOT NULL,
                        device_info VARCHAR(255) DEFAULT NULL,
                        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        INDEX idx_sec_events_user_id (user_id),
                        INDEX idx_sec_events_created_at (created_at)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS user_sessions (
                        session_id VARCHAR(128) PRIMARY KEY,
                        public_id VARCHAR(64) NOT NULL UNIQUE,
                        user_id BIGINT NOT NULL,
                        account_id BIGINT NULL,
                        device_info VARCHAR(255) DEFAULT NULL,
                        ip_address VARCHAR(64) DEFAULT NULL,
                        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        last_activity_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        expires_at TIMESTAMP NOT NULL,
                        is_revoked INT NOT NULL DEFAULT 0,
                        pin_failed_attempts INT NOT NULL DEFAULT 0,
                        INDEX idx_user_sessions_user_id (user_id),
                        INDEX idx_user_sessions_public_id (public_id),
                        INDEX idx_user_sessions_expires_at (expires_at)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);
                try {
                    stmt.execute("ALTER TABLE user_sessions ADD COLUMN pin_failed_attempts INT NOT NULL DEFAULT 0;");
                } catch (SQLException ignored) {}

                // Check demo accounts in MySQL
                try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM accounts")) {
                    if (rs.next() && rs.getInt(1) == 0) {
                        stmt.execute("""
                            INSERT INTO accounts (account_number, holder_name, pin_hash, balance, account_status, failed_attempts, base_currency)
                            VALUES 
                            ('100123456789', 'Alice Johnson', 'e7b91d24f0c8a6358123456789abcdef:7549fedfdc15f6ded75d3a248377a125040d9fd6aa88110ed16c7b923efa34fc', 5000.00, 'ACTIVE', 0, 'INR'),
                            ('100987654321', 'Bob Smith', 'e7b91d24f0c8a6358123456789abcdef:d1a02d3334a2bb8819e8bbc288f5663344c12d6f9aa7dd74a9d694562b6eaba7', 12500.50, 'ACTIVE', 0, 'INR'),
                            ('100555666777', 'Charlie Davis', 'e7b91d24f0c8a6358123456789abcdef:a95495ffd6d2fab43236f1d19bb8e529efe335c84bc5074ffd5c594fb74801d0', 250.00, 'ACTIVE', 0, 'INR');
                        """);

                        stmt.execute("""
                            INSERT INTO transactions (account_id, transaction_type, amount, balance_after, status)
                            VALUES 
                            (1, 'DEPOSIT', 3000.00, 3000.00, 'SUCCESS'),
                            (1, 'DEPOSIT', 2500.00, 5500.00, 'SUCCESS'),
                            (1, 'WITHDRAWAL', 500.00, 5000.00, 'SUCCESS'),
                            (2, 'DEPOSIT', 15000.00, 15000.00, 'SUCCESS'),
                            (2, 'WITHDRAWAL', 2499.50, 12500.50, 'SUCCESS');
                        """);
                    }
                }

                // Check demo users in MySQL
                try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM users")) {
                    if (rs.next() && rs.getInt(1) == 0) {
                        String defaultDemoPassHash = com.atm.util.PasswordHasher.hashPassword("VaultX@2026");
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO users (user_id, full_name, email, password_hash, email_verified) VALUES (?, ?, ?, ?, 1)")) {
                            ps.setLong(1, 1L);
                            ps.setString(2, "Alice Johnson");
                            ps.setString(3, "alice@vaultx.bank");
                            ps.setString(4, defaultDemoPassHash);
                            ps.executeUpdate();

                            ps.setLong(1, 2L);
                            ps.setString(2, "Bob Smith");
                            ps.setString(3, "bob@vaultx.bank");
                            ps.setString(4, defaultDemoPassHash);
                            ps.executeUpdate();

                            ps.setLong(1, 3L);
                            ps.setString(2, "Charlie Davis");
                            ps.setString(3, "charlie@vaultx.bank");
                            ps.setString(4, defaultDemoPassHash);
                            ps.executeUpdate();
                        }
                        stmt.execute("UPDATE accounts SET user_id = 1 WHERE account_id = 1;");
                        stmt.execute("UPDATE accounts SET user_id = 2 WHERE account_id = 2;");
                        stmt.execute("UPDATE accounts SET user_id = 3 WHERE account_id = 3;");
                    }
                }

                // Ensure all users have active linked bank accounts
                try {
                    try (ResultSet rsUsers = stmt.executeQuery("SELECT user_id, full_name FROM users WHERE user_id NOT IN (SELECT DISTINCT user_id FROM accounts WHERE user_id IS NOT NULL)")) {
                        while (rsUsers.next()) {
                            long missingUserId = rsUsers.getLong("user_id");
                            String missingName = rsUsers.getString("full_name");
                            String defPinHash = com.atm.util.PasswordHasher.hashPin("1234");
                            String defAccNum = "100" + String.format("%09d", 800000000L + missingUserId);
                            try (PreparedStatement psAcc = conn.prepareStatement(
                                    "INSERT INTO accounts (account_number, holder_name, pin_hash, balance, account_status, failed_attempts, user_id, base_currency) VALUES (?, ?, ?, 1000.00, 'ACTIVE', 0, ?, 'INR')")) {
                                psAcc.setString(1, defAccNum);
                                psAcc.setString(2, missingName);
                                psAcc.setString(3, defPinHash);
                                psAcc.setLong(4, missingUserId);
                                psAcc.executeUpdate();
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }
        } catch (SQLException e) {
            LOGGER.log(Level.WARNING, "Table verification warning: " + e.getMessage());
        }
    }

    public static boolean isFallbackMode() {
        return isFallbackMode;
    }

    public static String getActiveUrl() {
        return activeUrl;
    }
}

