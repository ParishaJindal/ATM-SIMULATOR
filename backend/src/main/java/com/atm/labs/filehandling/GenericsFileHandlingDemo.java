package com.atm.labs.filehandling;

import com.atm.labs.collections.Student;
import com.atm.labs.generics.Box;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * LAB 58-60: Generics and File Handling - Collections Integration.
 * Demonstrates generic Box<T> with String, Integer, and Student,
 * plus reading CSV Student records via BufferedReader, validating & parsing into ArrayList,
 * performing search/update, and writing updated records via BufferedWriter using try-with-resources.
 */
public class GenericsFileHandlingDemo {

    /**
     * Reads and validates Student records from a CSV file (rollNo,name,course,marks).
     * Malformed or blank rows are safely skipped rather than crashing the batch job.
     */
    public static ArrayList<Student> readStudentsFromCsv(Path inputCsv) throws IOException {
        ArrayList<Student> students = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(inputCsv, StandardCharsets.UTF_8)) {
            String line;
            boolean headerChecked = false;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) continue;

                // Skip optional header row
                if (!headerChecked && trimmed.toLowerCase().startsWith("rollno,")) {
                    headerChecked = true;
                    continue;
                }
                headerChecked = true;

                String[] parts = trimmed.split(",", -1);
                if (parts.length < 4) {
                    System.err.println("Skipping malformed CSV line (expected 4 columns): " + trimmed);
                    continue;
                }
                try {
                    int rollNo = Integer.parseInt(parts[0].trim());
                    String name = parts[1].trim();
                    String course = parts[2].trim();
                    double marks = Double.parseDouble(parts[3].trim());

                    if (rollNo <= 0 || name.isEmpty() || course.isEmpty() || marks < 0.0 || marks > 100.0) {
                        System.err.println("Skipping invalid student record: " + trimmed);
                        continue;
                    }
                    students.add(new Student(rollNo, name, marks, course));
                } catch (NumberFormatException nfe) {
                    System.err.println("Skipping unparseable numeric field in row: " + trimmed);
                }
            }
        }
        return students;
    }

    public static Optional<Student> searchAndUpdateStudent(List<Student> students, int rollNo, double newMarks) {
        for (Student s : students) {
            if (s.getRollNo() == rollNo) {
                s.setMarks(newMarks);
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }

    public static void writeStudentsToCsv(Path outputCsv, List<Student> students) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(outputCsv, StandardCharsets.UTF_8)) {
            writer.write("rollNo,name,course,marks");
            writer.newLine();
            for (Student s : students) {
                writer.write(String.format("%d,%s,%s,%.2f",
                        s.getRollNo(), s.getName(), s.getCourse(), s.getMarks()));
                writer.newLine();
            }
        }
    }

    public static void main(String[] args) throws IOException {
        System.out.println("=== LAB 58-60: Generics (Box<T>) & Buffered File I/O ===");

        // 1. Generic Box<T> with String, Integer, and Student
        Box<String> stringBox = new Box<>();
        stringBox.store("VaultX Core Java 21");

        Box<Integer> intBox = new Box<>();
        intBox.store(2026);

        Box<Student> studentBox = new Box<>();
        studentBox.store(new Student(101, "Aarav", 91.5, "Java"));

        System.out.println("Box<String>  : " + stringBox.get());
        System.out.println("Box<Integer> : " + intBox.get());
        System.out.println("Box<Student> : " + studentBox.get());

        // 2. CSV File Read -> Validate -> ArrayList -> Search/Update -> Write via try-with-resources
        Path tempDir = Files.createTempDirectory("vaultx-lab60-");
        Path inputCsv = tempDir.resolve("students_input.csv");
        Path outputCsv = tempDir.resolve("students_updated.csv");

        try (BufferedWriter seedWriter = Files.newBufferedWriter(inputCsv, StandardCharsets.UTF_8)) {
            seedWriter.write("rollNo,name,course,marks\n");
            seedWriter.write("101,Aarav Sharma,Java 21,86.00\n");
            seedWriter.write("102,Diya Patel,Databases,93.50\n");
            seedWriter.write("bad_id,Invalid Row,Java,70.0\n");
            seedWriter.write("103,Kabir Verma,Networks,78.00\n");
        }

        ArrayList<Student> records = readStudentsFromCsv(inputCsv);
        System.out.println("Loaded valid records from CSV (" + records.size() + "): " + records);

        searchAndUpdateStudent(records, 103, 89.50);
        writeStudentsToCsv(outputCsv, records);

        System.out.println("Written updated CSV to: " + outputCsv);
        System.out.println("Output File Contents:\n" + Files.readString(outputCsv, StandardCharsets.UTF_8));
    }
}
