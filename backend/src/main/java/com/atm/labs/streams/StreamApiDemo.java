package com.atm.labs.streams;

import com.atm.labs.functional.Employee;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * LAB 52-55: Stream API - Intermediate and Terminal Operations.
 * Demonstrates filter, map, sorted, distinct, limit, skip, count, min, max,
 * findFirst, anyMatch, and reduce, plus comparison with a conventional loop.
 */
public class StreamApiDemo {

    public static class StreamReport {
        public final List<Integer> distinctSortedTopNumbers;
        public final List<Integer> skippedNumbers;
        public final long highEarnerCount;
        public final Optional<Employee> lowestPaid;
        public final Optional<Employee> highestPaid;
        public final Optional<String> firstEngineeringName;
        public final boolean hasSixFigureSalary;
        public final double totalPayrollViaStream;
        public final double totalPayrollViaLoop;

        public StreamReport(List<Integer> distinctSortedTopNumbers, List<Integer> skippedNumbers,
                            long highEarnerCount, Optional<Employee> lowestPaid, Optional<Employee> highestPaid,
                            Optional<String> firstEngineeringName, boolean hasSixFigureSalary,
                            double totalPayrollViaStream, double totalPayrollViaLoop) {
            this.distinctSortedTopNumbers = distinctSortedTopNumbers;
            this.skippedNumbers = skippedNumbers;
            this.highEarnerCount = highEarnerCount;
            this.lowestPaid = lowestPaid;
            this.highestPaid = highestPaid;
            this.firstEngineeringName = firstEngineeringName;
            this.hasSixFigureSalary = hasSixFigureSalary;
            this.totalPayrollViaStream = totalPayrollViaStream;
            this.totalPayrollViaLoop = totalPayrollViaLoop;
        }
    }

    public static StreamReport runAllStreamOperations() {
        List<Integer> numbers = Arrays.asList(50, 10, 30, 10, 40, 20, 50, 60, 70);

        // Intermediate ops: filter() -> distinct() -> sorted() -> limit()
        List<Integer> topDistinct = numbers.stream()
                .filter(n -> n >= 20)
                .distinct()
                .sorted()
                .limit(4)
                .collect(Collectors.toList());

        // skip() + limit()
        List<Integer> skipped = numbers.stream()
                .distinct()
                .sorted()
                .skip(2)
                .limit(3)
                .collect(Collectors.toList());

        List<Employee> employees = Arrays.asList(
                new Employee(1, "Asha", "Engineering", 95000.0),
                new Employee(2, "Vikram", "Finance", 68000.0),
                new Employee(3, "Zoya", "Engineering", 120000.0),
                new Employee(4, "Manish", "Support", 48000.0),
                new Employee(5, "Kriti", "Finance", 84000.0)
        );

        long countAbove70k = employees.stream()
                .filter(e -> e.getSalary() > 70000.0)
                .count();

        Optional<Employee> minSal = employees.stream()
                .min(Comparator.comparingDouble(Employee::getSalary));

        Optional<Employee> maxSal = employees.stream()
                .max(Comparator.comparingDouble(Employee::getSalary));

        Optional<String> firstEngineer = employees.stream()
                .filter(e -> "Engineering".equals(e.getDepartment()))
                .map(Employee::getName)
                .findFirst();

        boolean anySixFigures = employees.stream()
                .anyMatch(e -> e.getSalary() >= 100000.0);

        // reduce() vs conventional loop
        double streamTotal = employees.stream()
                .map(Employee::getSalary)
                .reduce(0.0, Double::sum);

        double loopTotal = 0.0;
        List<String> loopEngineeringNames = new ArrayList<>();
        for (Employee e : employees) {
            loopTotal += e.getSalary();
            if ("Engineering".equals(e.getDepartment())) {
                loopEngineeringNames.add(e.getName());
            }
        }
        System.out.println("Conventional loop Engineering names: " + loopEngineeringNames);

        return new StreamReport(topDistinct, skipped, countAbove70k, minSal, maxSal,
                firstEngineer, anySixFigures, streamTotal, loopTotal);
    }

    public static void main(String[] args) {
        System.out.println("=== LAB 52-55: Stream API Operations ===");
        StreamReport r = runAllStreamOperations();
        System.out.println("filter + distinct + sorted + limit(4) : " + r.distinctSortedTopNumbers);
        System.out.println("distinct + sorted + skip(2) + limit(3): " + r.skippedNumbers);
        System.out.println("count() salary > 70k                  : " + r.highEarnerCount);
        System.out.println("min() salary                          : " + r.lowestPaid.orElse(null));
        System.out.println("max() salary                          : " + r.highestPaid.orElse(null));
        System.out.println("findFirst() Engineering               : " + r.firstEngineeringName.orElse("None"));
        System.out.println("anyMatch() >= 100k                    : " + r.hasSixFigureSalary);
        System.out.println("reduce() total payroll                : " + r.totalPayrollViaStream);
        System.out.println("Conventional loop total payroll       : " + r.totalPayrollViaLoop);
    }
}
