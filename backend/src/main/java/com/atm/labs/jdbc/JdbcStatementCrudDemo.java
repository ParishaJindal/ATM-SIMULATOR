package com.atm.labs.jdbc;

import com.atm.labs.collections.Student;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

/**
 * LAB 31-33: JDBC executeQuery() and executeUpdate().
 * Accepts Student input and performs INSERT, UPDATE, DELETE using executeUpdate()
 * returning affected row counts, and SELECT using executeQuery().
 */
public class JdbcStatementCrudDemo {

    private static String sanitizeSqlLiteral(String input) {
        return input == null ? "" : input.replace("'", "''").trim();
    }

    public static int insertStudent(Connection conn, Student student) throws SQLException {
        LabDatabaseHelper.ensureLabStudentsTable(conn);
        String sql = String.format(
                "INSERT INTO lab_students (student_id, name, course, marks) VALUES (%d, '%s', '%s', %.2f)",
                student.getRollNo(),
                sanitizeSqlLiteral(student.getName()),
                sanitizeSqlLiteral(student.getCourse()),
                student.getMarks()
        );
        try (Statement stmt = conn.createStatement()) {
            return stmt.executeUpdate(sql);
        }
    }

    public static int updateStudentMarks(Connection conn, int studentId, double newMarks) throws SQLException {
        String sql = String.format("UPDATE lab_students SET marks = %.2f WHERE student_id = %d", newMarks, studentId);
        try (Statement stmt = conn.createStatement()) {
            return stmt.executeUpdate(sql);
        }
    }

    public static int deleteStudent(Connection conn, int studentId) throws SQLException {
        String sql = "DELETE FROM lab_students WHERE student_id = " + studentId;
        try (Statement stmt = conn.createStatement()) {
            return stmt.executeUpdate(sql);
        }
    }

    public static List<Student> selectAllStudents(Connection conn) throws SQLException {
        List<Student> list = new ArrayList<>();
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT student_id, name, course, marks FROM lab_students ORDER BY student_id")) {
            while (rs.next()) {
                list.add(new Student(
                        rs.getInt("student_id"),
                        rs.getString("name"),
                        rs.getDouble("marks"),
                        rs.getString("course")
                ));
            }
        }
        return list;
    }

    public static void main(String[] args) throws SQLException {
        System.out.println("=== LAB 31-33: executeUpdate() & executeQuery() Demo ===");
        try (Connection conn = LabDatabaseHelper.getConnection()) {
            LabDatabaseHelper.clearLabStudentsTable(conn);

            Student inputStudent;
            if (args.length > 0 && "--interactive".equalsIgnoreCase(args[0])) {
                Scanner scanner = new Scanner(System.in);
                System.out.print("Enter Student ID: ");
                int id = Integer.parseInt(scanner.nextLine().trim());
                System.out.print("Enter Name: ");
                String name = scanner.nextLine().trim();
                System.out.print("Enter Course: ");
                String course = scanner.nextLine().trim();
                System.out.print("Enter Marks: ");
                double marks = Double.parseDouble(scanner.nextLine().trim());
                inputStudent = new Student(id, name, marks, course);
            } else {
                inputStudent = new Student(10, "Meera Nair", 87.5, "Core Java 21");
            }

            int inserted = insertStudent(conn, inputStudent);
            System.out.println("INSERT affected rows : " + inserted);
            insertStudent(conn, new Student(11, "Vikram Joshi", 79.0, "Operating Systems"));

            int updated = updateStudentMarks(conn, inputStudent.getRollNo(), 93.0);
            System.out.println("UPDATE affected rows : " + updated);

            System.out.println("SELECT via executeQuery():");
            for (Student s : selectAllStudents(conn)) {
                System.out.println("  " + s);
            }

            int deleted = deleteStudent(conn, 11);
            System.out.println("DELETE affected rows : " + deleted);
        }
    }
}
