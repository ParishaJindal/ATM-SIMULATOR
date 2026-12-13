package com.atm.labs.jdbc;

import com.atm.labs.collections.Student;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * LAB 34-36: PreparedStatement and Parameterized SQL.
 * Demonstrates INSERT, SEARCH, and UPDATE with '?' placeholders using setInt(), setString(),
 * and setDouble(), and compares security against SQL string concatenation.
 */
public class PreparedStatementDemo {

    public static int insertPrepared(Connection conn, Student s) throws SQLException {
        LabDatabaseHelper.ensureLabStudentsTable(conn);
        String sql = "INSERT INTO lab_students (student_id, name, course, marks) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, s.getRollNo());
            ps.setString(2, s.getName());
            ps.setString(3, s.getCourse());
            ps.setDouble(4, s.getMarks());
            return ps.executeUpdate();
        }
    }

    public static Optional<Student> searchByIdPrepared(Connection conn, int id) throws SQLException {
        String sql = "SELECT student_id, name, course, marks FROM lab_students WHERE student_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new Student(
                            rs.getInt("student_id"),
                            rs.getString("name"),
                            rs.getDouble("marks"),
                            rs.getString("course")
                    ));
                }
            }
        }
        return Optional.empty();
    }

    public static List<Student> searchByNamePrepared(Connection conn, String nameQuery) throws SQLException {
        List<Student> matches = new ArrayList<>();
        String sql = "SELECT student_id, name, course, marks FROM lab_students WHERE name = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, nameQuery);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    matches.add(new Student(
                            rs.getInt("student_id"),
                            rs.getString("name"),
                            rs.getDouble("marks"),
                            rs.getString("course")
                    ));
                }
            }
        }
        return matches;
    }

    public static int updateMarksPrepared(Connection conn, int id, String course, double marks) throws SQLException {
        String sql = "UPDATE lab_students SET course = ?, marks = ? WHERE student_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, course);
            ps.setDouble(2, marks);
            ps.setInt(3, id);
            return ps.executeUpdate();
        }
    }

    /**
     * Contrasts SQL string concatenation vulnerability against PreparedStatement parameter binding.
     */
    public static int unsafeConcatenatedLookupCount(Connection conn, String rawName) throws SQLException {
        String unsafeSql = "SELECT student_id FROM lab_students WHERE name = '" + rawName + "'";
        int count = 0;
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(unsafeSql)) {
            while (rs.next()) count++;
        }
        return count;
    }

    public static void main(String[] args) throws SQLException {
        System.out.println("=== LAB 34-36: PreparedStatement vs String Concatenation ===");
        try (Connection conn = LabDatabaseHelper.getConnection()) {
            LabDatabaseHelper.clearLabStudentsTable(conn);

            insertPrepared(conn, new Student(201, "Siddharth Sen", 89.25, "Data Structures"));
            insertPrepared(conn, new Student(202, "Nisha Kapoor", 95.00, "Java Backend"));

            System.out.println("Search ID 201: " + searchByIdPrepared(conn, 201).orElse(null));
            updateMarksPrepared(conn, 201, "Advanced Java", 92.75);
            System.out.println("After Update : " + searchByIdPrepared(conn, 201).orElse(null));

            // SQL Injection payload demonstration
            String injectionPayload = "' OR '1'='1";
            int unsafeCount = unsafeConcatenatedLookupCount(conn, injectionPayload);
            int safeCount = searchByNamePrepared(conn, injectionPayload).size();

            System.out.println("Unsafe String Concatenation matches for injection payload : " + unsafeCount + " (VULNERABLE)");
            System.out.println("PreparedStatement matches for injection payload         : " + safeCount + " (SAFE - treated strictly as literal data)");
            System.out.println("Why PreparedStatement is safer: DB pre-compiles SQL structure separately from bound '?' parameter values.");
        }
    }
}
