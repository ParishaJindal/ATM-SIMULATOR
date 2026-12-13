package com.atm.labs.streams;

import com.atm.labs.collections.Student;

import java.util.Arrays;
import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * LAB 56-57: Collectors and Stream-Based Analytics.
 * Demonstrates toList(), toSet(), joining(), groupingBy(), partitioningBy(),
 * counting(), and summarizingDouble() on Student records.
 */
public class CollectorsDemo {

    public static class AnalyticsSnapshot {
        public final List<String> namesList;
        public final Set<String> coursesSet;
        public final String joinedNames;
        public final Map<String, List<Student>> groupedByCourse;
        public final Map<String, Long> countsByCourse;
        public final Map<Boolean, List<Student>> passFailPartition;
        public final DoubleSummaryStatistics marksStats;

        public AnalyticsSnapshot(List<String> namesList, Set<String> coursesSet, String joinedNames,
                                 Map<String, List<Student>> groupedByCourse, Map<String, Long> countsByCourse,
                                 Map<Boolean, List<Student>> passFailPartition, DoubleSummaryStatistics marksStats) {
            this.namesList = namesList;
            this.coursesSet = coursesSet;
            this.joinedNames = joinedNames;
            this.groupedByCourse = groupedByCourse;
            this.countsByCourse = countsByCourse;
            this.passFailPartition = passFailPartition;
            this.marksStats = marksStats;
        }
    }

    public static AnalyticsSnapshot computeStudentAnalytics(List<Student> students, double passThreshold) {
        List<String> namesList = students.stream()
                .map(Student::getName)
                .collect(Collectors.toList());

        Set<String> uniqueCourses = students.stream()
                .map(Student::getCourse)
                .collect(Collectors.toSet());

        String joinedNames = students.stream()
                .map(Student::getName)
                .collect(Collectors.joining(", "));

        Map<String, List<Student>> byCourse = students.stream()
                .collect(Collectors.groupingBy(Student::getCourse));

        Map<String, Long> countByCourse = students.stream()
                .collect(Collectors.groupingBy(Student::getCourse, Collectors.counting()));

        Map<Boolean, List<Student>> passFail = students.stream()
                .collect(Collectors.partitioningBy(s -> s.getMarks() >= passThreshold));

        DoubleSummaryStatistics stats = students.stream()
                .collect(Collectors.summarizingDouble(Student::getMarks));

        return new AnalyticsSnapshot(namesList, uniqueCourses, joinedNames, byCourse, countByCourse, passFail, stats);
    }

    public static List<Student> sampleStudents() {
        return Arrays.asList(
                new Student(1, "Aarav", 88.0, "Java"),
                new Student(2, "Diya", 94.5, "Java"),
                new Student(3, "Kabir", 34.0, "SQL"),
                new Student(4, "Meera", 76.0, "SQL"),
                new Student(5, "Rohan", 52.5, "Networks")
        );
    }

    public static void main(String[] args) {
        System.out.println("=== LAB 56-57: Collectors & Stream-Based Analytics ===");
        AnalyticsSnapshot snap = computeStudentAnalytics(sampleStudents(), 40.0);

        System.out.println("toList() names     : " + snap.namesList);
        System.out.println("toSet() courses    : " + snap.coursesSet);
        System.out.println("joining()          : " + snap.joinedNames);
        System.out.println("groupingBy(course) : " + snap.groupedByCourse);
        System.out.println("counting() by grp  : " + snap.countsByCourse);
        System.out.println("Pass Students (>=40): " + snap.passFailPartition.get(true));
        System.out.println("Fail Students (<40) : " + snap.passFailPartition.get(false));
        System.out.printf("Summary -> Count=%d, Avg=%.2f, Min=%.2f, Max=%.2f%n",
                snap.marksStats.getCount(), snap.marksStats.getAverage(),
                snap.marksStats.getMin(), snap.marksStats.getMax());
    }
}
