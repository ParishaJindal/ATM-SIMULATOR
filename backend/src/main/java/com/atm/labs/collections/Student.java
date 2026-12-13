package com.atm.labs.collections;

import java.util.Objects;

/**
 * Student domain model used across Collections, JDBC, Collectors, Generics, and File Handling labs.
 */
public class Student {

    private int rollNo;
    private String name;
    private double marks;
    private String course;

    public Student(int rollNo, String name, double marks) {
        this(rollNo, name, marks, "Computer Science");
    }

    public Student(int rollNo, String name, double marks, String course) {
        this.rollNo = rollNo;
        this.name = name;
        this.marks = marks;
        this.course = course;
    }

    public int getRollNo() {
        return rollNo;
    }

    public void setRollNo(int rollNo) {
        this.rollNo = rollNo;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public double getMarks() {
        return marks;
    }

    public void setMarks(double marks) {
        this.marks = marks;
    }

    public String getCourse() {
        return course;
    }

    public void setCourse(String course) {
        this.course = course;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Student student)) return false;
        return rollNo == student.rollNo;
    }

    @Override
    public int hashCode() {
        return Objects.hash(rollNo);
    }

    @Override
    public String toString() {
        return String.format("Student{rollNo=%d, name='%s', course='%s', marks=%.2f}",
                rollNo, name, course, marks);
    }
}
