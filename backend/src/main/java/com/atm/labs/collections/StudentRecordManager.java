package com.atm.labs.collections;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * LAB 1-3: Collections Revisit - Integrated Record Manager.
 * Demonstrates ArrayList (ordered storage), HashSet (uniqueness enforcement),
 * HashMap<Integer, Student> (O(1) ID lookup), CRUD operations, and Comparator sorting.
 */
public class StudentRecordManager {

    // Ordered collection storing all student records
    private final List<Student> studentList = new ArrayList<>();
    // Set enforcing unique student roll numbers and unique names
    private final Set<Integer> uniqueRollNumbers = new HashSet<>();
    private final Set<String> uniqueNames = new HashSet<>();
    // Map enabling fast O(1) lookup by rollNo
    private final Map<Integer, Student> studentMap = new HashMap<>();

    /**
     * Adds a student if both rollNo and normalized name are unique.
     */
    public boolean addStudent(Student student) {
        if (student == null || student.getName() == null || student.getName().isBlank()) {
            return false;
        }
        String normalizedName = student.getName().trim().toLowerCase();
        if (uniqueRollNumbers.contains(student.getRollNo()) || uniqueNames.contains(normalizedName)) {
            return false;
        }
        uniqueRollNumbers.add(student.getRollNo());
        uniqueNames.add(normalizedName);
        studentList.add(student);
        studentMap.put(student.getRollNo(), student);
        return true;
    }

    /**
     * Searches a student in O(1) average time using HashMap<Integer, Student>.
     */
    public Optional<Student> searchById(int rollNo) {
        return Optional.ofNullable(studentMap.get(rollNo));
    }

    /**
     * Updates an existing student's name and marks across List, Set, and Map.
     */
    public boolean updateStudent(int rollNo, String newName, double newMarks) {
        Student existing = studentMap.get(rollNo);
        if (existing == null || newName == null || newName.isBlank()) {
            return false;
        }
        String oldNormalized = existing.getName().trim().toLowerCase();
        String newNormalized = newName.trim().toLowerCase();
        if (!oldNormalized.equals(newNormalized) && uniqueNames.contains(newNormalized)) {
            return false;
        }
        uniqueNames.remove(oldNormalized);
        uniqueNames.add(newNormalized);
        existing.setName(newName.trim());
        existing.setMarks(newMarks);
        return true;
    }

    /**
     * Deletes a student record cleanly from List, HashSet, and HashMap.
     */
    public boolean deleteStudent(int rollNo) {
        Student removed = studentMap.remove(rollNo);
        if (removed == null) {
            return false;
        }
        uniqueRollNumbers.remove(rollNo);
        uniqueNames.remove(removed.getName().trim().toLowerCase());
        studentList.remove(removed);
        return true;
    }

    /**
     * Returns a copy of students sorted by marks (ascending or descending) using Comparator.
     */
    public List<Student> sortByMarks(boolean descending) {
        List<Student> sorted = new ArrayList<>(studentList);
        Comparator<Student> marksComparator = Comparator.comparingDouble(Student::getMarks)
                .thenComparingInt(Student::getRollNo);
        if (descending) {
            marksComparator = marksComparator.reversed();
        }
        sorted.sort(marksComparator);
        return sorted;
    }

    public List<Student> getAllStudents() {
        return Collections.unmodifiableList(studentList);
    }

    public Set<Integer> getUniqueRollNumbers() {
        return Collections.unmodifiableSet(uniqueRollNumbers);
    }

    public Set<String> getUniqueNames() {
        return Collections.unmodifiableSet(uniqueNames);
    }

    public void displayStudents(String heading, List<Student> records) {
        System.out.println("\n--- " + heading + " ---");
        if (records.isEmpty()) {
            System.out.println("No student records found.");
            return;
        }
        for (Student s : records) {
            System.out.println("  " + s);
        }
    }

    public static void main(String[] args) {
        StudentRecordManager manager = new StudentRecordManager();

        // 1. Add records (duplicate rollNo or duplicate name is rejected via HashSet)
        System.out.println("Adding students...");
        System.out.println("Added 101 (Aarav): " + manager.addStudent(new Student(101, "Aarav Sharma", 88.5)));
        System.out.println("Added 102 (Diya): " + manager.addStudent(new Student(102, "Diya Patel", 94.0)));
        System.out.println("Added 103 (Kabir): " + manager.addStudent(new Student(103, "Kabir Verma", 76.25)));
        System.out.println("Duplicate rollNo 101 rejected: " + !manager.addStudent(new Student(101, "Other Name", 70.0)));
        System.out.println("Duplicate name 'Diya Patel' rejected: " + !manager.addStudent(new Student(104, "Diya Patel", 80.0)));

        manager.displayStudents("All Records (Insertion Order in ArrayList)", manager.getAllStudents());

        // 2. Search via HashMap
        System.out.println("\nSearch Roll No 102: " + manager.searchById(102).orElse(null));

        // 3. Update
        manager.updateStudent(103, "Kabir Verma", 91.5);
        System.out.println("After updating Roll No 103 marks -> " + manager.searchById(103).orElse(null));

        // 4. Sort using Comparator
        manager.displayStudents("Sorted by Marks Descending (Comparator)", manager.sortByMarks(true));

        // 5. Delete
        System.out.println("\nDeleted Roll No 101: " + manager.deleteStudent(101));
        manager.displayStudents("Final Records", manager.getAllStudents());
        System.out.println("Unique IDs tracked in HashSet: " + manager.getUniqueRollNumbers());
    }
}
