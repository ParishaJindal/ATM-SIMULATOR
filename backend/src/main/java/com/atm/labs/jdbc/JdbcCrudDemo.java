package com.atm.labs.jdbc;

import com.atm.labs.collections.Student;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Scanner;

/**
 * LAB 37-39: Menu-Driven Console JDBC CRUD Application.
 * Options: 1. Add  2. Display All  3. Search by ID  4. Update  5. Delete  6. Exit
 */
public class JdbcCrudDemo {

    public int addStudent(Connection conn, Student student) throws SQLException {
        return PreparedStatementDemo.insertPrepared(conn, student);
    }

    public List<Student> displayAllStudents(Connection conn) throws SQLException {
        LabDatabaseHelper.ensureLabStudentsTable(conn);
        List<Student> list = new ArrayList<>();
        String sql = "SELECT student_id, name, course, marks FROM lab_students ORDER BY student_id";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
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

    public Optional<Student> searchById(Connection conn, int id) throws SQLException {
        return PreparedStatementDemo.searchByIdPrepared(conn, id);
    }

    public int updateStudent(Connection conn, int id, String name, String course, double marks) throws SQLException {
        String sql = "UPDATE lab_students SET name = ?, course = ?, marks = ? WHERE student_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, course);
            ps.setDouble(3, marks);
            ps.setInt(4, id);
            return ps.executeUpdate();
        }
    }

    public int deleteStudent(Connection conn, int id) throws SQLException {
        String sql = "DELETE FROM lab_students WHERE student_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate();
        }
    }

    /**
     * Runs the interactive menu loop over the provided Scanner stream.
     */
    public void runMenuLoop(Connection conn, Scanner scanner) throws SQLException {
        LabDatabaseHelper.ensureLabStudentsTable(conn);
        boolean running = true;

        while (running && scanner.hasNextLine()) {
            System.out.println("\n=== JDBC Student CRUD Menu ===");
            System.out.println("1. Add  2. Display All  3. Search by ID  4. Update  5. Delete  6. Exit");
            System.out.print("Choice: ");
            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1" -> {
                    System.out.print("ID: ");
                    int id = Integer.parseInt(scanner.nextLine().trim());
                    System.out.print("Name: ");
                    String name = scanner.nextLine().trim();
                    System.out.print("Course: ");
                    String course = scanner.nextLine().trim();
                    System.out.print("Marks: ");
                    double marks = Double.parseDouble(scanner.nextLine().trim());
                    int rows = addStudent(conn, new Student(id, name, marks, course));
                    System.out.println("Added (" + rows + " row).");
                }
                case "2" -> {
                    List<Student> all = displayAllStudents(conn);
                    System.out.println("All Students (" + all.size() + "):");
                    all.forEach(s -> System.out.println("  " + s));
                }
                case "3" -> {
                    System.out.print("Search ID: ");
                    int id = Integer.parseInt(scanner.nextLine().trim());
                    System.out.println("Result: " + searchById(conn, id).map(Student::toString).orElse("Not Found"));
                }
                case "4" -> {
                    System.out.print("Update ID: ");
                    int id = Integer.parseInt(scanner.nextLine().trim());
                    System.out.print("New Name: ");
                    String name = scanner.nextLine().trim();
                    System.out.print("New Course: ");
                    String course = scanner.nextLine().trim();
                    System.out.print("New Marks: ");
                    double marks = Double.parseDouble(scanner.nextLine().trim());
                    int rows = updateStudent(conn, id, name, course, marks);
                    System.out.println("Updated (" + rows + " row).");
                }
                case "5" -> {
                    System.out.print("Delete ID: ");
                    int id = Integer.parseInt(scanner.nextLine().trim());
                    int rows = deleteStudent(conn, id);
                    System.out.println("Deleted (" + rows + " row).");
                }
                case "6" -> {
                    System.out.println("Exiting CRUD Menu.");
                    running = false;
                }
                default -> System.out.println("Invalid choice: " + choice);
            }
        }
    }

    public static void main(String[] args) throws SQLException {
        JdbcCrudDemo app = new JdbcCrudDemo();
        try (Connection conn = LabDatabaseHelper.getConnection()) {
            if (args.length > 0 && "--interactive".equalsIgnoreCase(args[0])) {
                app.runMenuLoop(conn, new Scanner(System.in));
            } else {
                // Automated menu walkthrough so running without stdin demonstrates all 6 options
                LabDatabaseHelper.clearLabStudentsTable(conn);
                String scriptedInput = String.join("\n",
                        "1", "301", "Ishaan Kulkarni", "Core Java", "85.0",
                        "1", "302", "Tara Menon", "Databases", "92.0",
                        "2",
                        "3", "301",
                        "4", "301", "Ishaan Kulkarni", "Core Java 21", "90.5",
                        "5", "302",
                        "2",
                        "6"
                ) + "\n";
                app.runMenuLoop(conn, new Scanner(new ByteArrayInputStream(scriptedInput.getBytes(StandardCharsets.UTF_8))));
            }
        }
    }
}
