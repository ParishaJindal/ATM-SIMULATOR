package com.atm.labs.jdbc;

import com.atm.database.DatabaseConnection;
import com.atm.labs.collections.Student;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * LAB 28-30: JDBC Connection and Basic Statement Execution.
 * Demonstrates establishing a Connection via DriverManager, creating the lab_students table,
 * running INSERT and SELECT with Statement, and closing resources via try-with-resources.
 */
public class JdbcConnectionDemo {

    private static Connection openDirectDriverManagerConnection() throws SQLException {
        DatabaseConnection.initializeDatabase();
        String url = DatabaseConnection.getActiveUrl();
        if (DatabaseConnection.isFallbackMode()) {
            return DriverManager.getConnection(url);
        }
        String user = System.getenv("DB_USER") != null ? System.getenv("DB_USER") : "root";
        String pass = System.getenv("DB_PASSWORD") != null ? System.getenv("DB_PASSWORD") : "root";
        return DriverManager.getConnection(url, user, pass);
    }

    public static List<Student> runBasicStatementDemo() throws SQLException {
        List<Student> rows = new ArrayList<>();

        // All JDBC resources managed cleanly with try-with-resources
        try (Connection conn = openDirectDriverManagerConnection();
             Statement stmt = conn.createStatement()) {

            LabDatabaseHelper.clearLabStudentsTable(conn);

            // Execute basic Statement INSERTs
            stmt.executeUpdate("INSERT INTO lab_students (student_id, name, course, marks) VALUES (1, 'Ananya Rao', 'Java Programming', 91.5)");
            stmt.executeUpdate("INSERT INTO lab_students (student_id, name, course, marks) VALUES (2, 'Rohan Mehta', 'DBMS & SQL', 84.0)");

            // Execute basic Statement SELECT
            try (ResultSet rs = stmt.executeQuery("SELECT student_id, name, course, marks FROM lab_students ORDER BY student_id")) {
                while (rs.next()) {
                    Student s = new Student(
                            rs.getInt("student_id"),
                            rs.getString("name"),
                            rs.getDouble("marks"),
                            rs.getString("course")
                    );
                    rows.add(s);
                    System.out.println("Row from DB -> " + s);
                }
            }
        }
        return rows;
    }

    public static void main(String[] args) throws SQLException {
        System.out.println("=== LAB 28-30: DriverManager & Statement Demo ===");
        List<Student> rows = runBasicStatementDemo();
        System.out.println("Retrieved " + rows.size() + " rows using DriverManager + Statement.");
    }
}
