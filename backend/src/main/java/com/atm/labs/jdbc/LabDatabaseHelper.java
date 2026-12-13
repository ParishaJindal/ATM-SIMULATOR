package com.atm.labs.jdbc;

import com.atm.database.DatabaseConnection;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Shared database setup helper for JDBC Lab exercises.
 * Uses isolated lab tables (lab_students, lab_accounts) so production VaultX ATM tables
 * are never altered or polluted.
 */
public final class LabDatabaseHelper {

    private LabDatabaseHelper() {
    }

    public static Connection getConnection() throws SQLException {
        return DatabaseConnection.getConnection();
    }

    public static void ensureLabStudentsTable(Connection conn) throws SQLException {
        String ddl = """
                CREATE TABLE IF NOT EXISTS lab_students (
                    student_id INT PRIMARY KEY,
                    name VARCHAR(120) NOT NULL,
                    course VARCHAR(100) NOT NULL,
                    marks DOUBLE NOT NULL
                )
                """;
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(ddl);
        }
    }

    public static void clearLabStudentsTable(Connection conn) throws SQLException {
        ensureLabStudentsTable(conn);
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM lab_students");
        }
    }
}
