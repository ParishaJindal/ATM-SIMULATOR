package com.atm.labs.jdbc;

import com.atm.labs.collections.Student;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * LAB 40-42: ResultSet Processing and Java Object Mapping.
 * Executes SELECT, extracts typed columns via getInt(), getString(), getDouble(),
 * constructs Student objects per row, and collects them into an ArrayList.
 */
public class ResultSetMappingDemo {

    public static ArrayList<Student> fetchStudentsAsObjects(Connection conn) throws SQLException {
        LabDatabaseHelper.ensureLabStudentsTable(conn);
        ArrayList<Student> mappedStudents = new ArrayList<>();

        String sql = "SELECT student_id, name, course, marks FROM lab_students ORDER BY student_id";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int id = rs.getInt("student_id");
                String name = rs.getString("name");
                String course = rs.getString("course");
                double marks = rs.getDouble("marks");

                mappedStudents.add(new Student(id, name, marks, course));
            }
        }
        return mappedStudents;
    }

    public static void main(String[] args) throws SQLException {
        System.out.println("=== LAB 40-42: ResultSet -> ArrayList<Student> Object Mapping ===");
        try (Connection conn = LabDatabaseHelper.getConnection()) {
            LabDatabaseHelper.clearLabStudentsTable(conn);
            PreparedStatementDemo.insertPrepared(conn, new Student(401, "Devika Nair", 93.5, "Software Design"));
            PreparedStatementDemo.insertPrepared(conn, new Student(402, "Arjun Malhotra", 81.0, "Computer Networks"));

            ArrayList<Student> students = fetchStudentsAsObjects(conn);
            System.out.println("Mapped " + students.size() + " Java objects:");
            students.forEach(s -> System.out.println("  " + s));
        }
    }
}
