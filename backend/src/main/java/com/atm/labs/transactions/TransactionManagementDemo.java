package com.atm.labs.transactions;

import com.atm.labs.jdbc.LabDatabaseHelper;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * LAB 47-49: Transaction Management (commit/rollback) and SQLException Handling.
 * Uses an isolated lab_accounts table to demonstrate a 2-step transfer with setAutoCommit(false),
 * commit() on complete success, rollback() on error, and detailed SQLException diagnostics.
 */
public class TransactionManagementDemo {

    public static void ensureAndResetLabAccounts(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS lab_accounts (
                        acc_id INT PRIMARY KEY,
                        holder VARCHAR(100) NOT NULL,
                        balance DOUBLE NOT NULL CHECK (balance >= 0)
                    )
                    """);
            stmt.executeUpdate("DELETE FROM lab_accounts");
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO lab_accounts (acc_id, holder, balance) VALUES (?, ?, ?)")) {
            ps.setInt(1, 1);
            ps.setString(2, "Alice (Lab)");
            ps.setDouble(3, 5000.00);
            ps.executeUpdate();

            ps.setInt(1, 2);
            ps.setString(2, "Bob (Lab)");
            ps.setDouble(3, 2000.00);
            ps.executeUpdate();
        }
    }

    public static BigDecimal getBalance(Connection conn, int accId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT balance FROM lab_accounts WHERE acc_id = ?")) {
            ps.setInt(1, accId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return BigDecimal.valueOf(rs.getDouble("balance")).setScale(2);
                }
            }
        }
        throw new SQLException("Lab account " + accId + " not found", "02000", 1404);
    }

    /**
     * Executes an atomic 2-step transfer. When simulateSqlFailureAfterDebit is true,
     * step 2 triggers a deliberate SQLException so rollback() undoes step 1 cleanly.
     */
    public static boolean executeTwoStepTransfer(Connection conn, int fromAccId, int toAccId,
                                                 double amount, boolean simulateSqlFailureAfterDebit) {
        boolean previousAutoCommit = true;
        try {
            previousAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);

            // Step 1: Debit source account (CHECK constraint balance >= 0 prevents negative balance)
            try (PreparedStatement debitPs = conn.prepareStatement(
                    "UPDATE lab_accounts SET balance = balance - ? WHERE acc_id = ?")) {
                debitPs.setDouble(1, amount);
                debitPs.setInt(2, fromAccId);
                int rows = debitPs.executeUpdate();
                if (rows == 0) {
                    throw new SQLException("Source account missing: " + fromAccId, "02000", 1001);
                }
            }

            // Optional fault injection to prove Step 1 is rolled back when Step 2 fails
            if (simulateSqlFailureAfterDebit) {
                try (Statement badStmt = conn.createStatement()) {
                    badStmt.executeUpdate("UPDATE non_existent_lab_table SET balance = 0");
                }
            }

            // Step 2: Credit destination account
            try (PreparedStatement creditPs = conn.prepareStatement(
                    "UPDATE lab_accounts SET balance = balance + ? WHERE acc_id = ?")) {
                creditPs.setDouble(1, amount);
                creditPs.setInt(2, toAccId);
                int rows = creditPs.executeUpdate();
                if (rows == 0) {
                    throw new SQLException("Destination account missing: " + toAccId, "02000", 1002);
                }
            }

            conn.commit();
            System.out.println("Transaction COMMITTED successfully (" + amount + " from #" + fromAccId + " -> #" + toAccId + ")");
            return true;

        } catch (SQLException sqlEx) {
            System.err.println("SQLException caught -> SQLState: " + sqlEx.getSQLState()
                    + " | ErrorCode: " + sqlEx.getErrorCode()
                    + " | Message: " + sqlEx.getMessage());
            try {
                conn.rollback();
                System.out.println("Transaction ROLLED BACK cleanly; no partial update persisted.");
            } catch (SQLException rbEx) {
                System.err.println("Rollback failed: " + rbEx.getMessage());
            }
            return false;
        } finally {
            try {
                conn.setAutoCommit(previousAutoCommit);
            } catch (SQLException ignored) {
            }
        }
    }

    public static void main(String[] args) throws SQLException {
        System.out.println("=== LAB 47-49: JDBC Transaction Management (commit / rollback) ===");
        try (Connection conn = LabDatabaseHelper.getConnection()) {
            ensureAndResetLabAccounts(conn);
            System.out.println("Initial Balances -> Acc#1: " + getBalance(conn, 1) + ", Acc#2: " + getBalance(conn, 2));

            // 1. Successful commit
            executeTwoStepTransfer(conn, 1, 2, 1000.00, false);
            System.out.println("After Commit     -> Acc#1: " + getBalance(conn, 1) + ", Acc#2: " + getBalance(conn, 2));

            // 2. Simulated failure after debit -> full rollback
            executeTwoStepTransfer(conn, 1, 2, 1500.00, true);
            System.out.println("After Rollback   -> Acc#1: " + getBalance(conn, 1) + ", Acc#2: " + getBalance(conn, 2));
        }
    }
}
