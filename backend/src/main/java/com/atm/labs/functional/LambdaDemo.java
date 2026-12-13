package com.atm.labs.functional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * LAB 50-51: Lambda Expressions, Functional Interfaces, and Method References.
 * Compares sorting Employees via anonymous Comparator vs Lambda expression,
 * and demonstrates Predicate, Function, Consumer, Supplier, and method references.
 */
public class LambdaDemo {

    public static List<Employee> createSampleEmployees() {
        List<Employee> list = new ArrayList<>();
        list.add(new Employee(1, "Kiran Verma", "Engineering", 92000.0));
        list.add(new Employee(2, "Neha Iyer", "Finance", 74000.0));
        list.add(new Employee(3, "Rohan Das", "Engineering", 108000.0));
        list.add(new Employee(4, "Priya Menon", "Operations", 62000.0));
        return list;
    }

    public static List<Employee> sortWithAnonymousComparator(List<Employee> input) {
        List<Employee> copy = new ArrayList<>(input);
        copy.sort(new Comparator<Employee>() {
            @Override
            public int compare(Employee e1, Employee e2) {
                return Double.compare(e1.getSalary(), e2.getSalary());
            }
        });
        return copy;
    }

    public static List<Employee> sortWithLambdaComparator(List<Employee> input) {
        List<Employee> copy = new ArrayList<>(input);
        copy.sort((e1, e2) -> Double.compare(e2.getSalary(), e1.getSalary())); // Descending by salary
        return copy;
    }

    public static void main(String[] args) {
        System.out.println("=== LAB 50-51: Lambda Expressions & Functional Interfaces ===");

        // 1. Supplier<Employee>
        Supplier<Employee> defaultEmployeeSupplier = () -> new Employee(99, "Guest Trainee", "Training", 35000.0);
        List<Employee> employees = createSampleEmployees();
        employees.add(defaultEmployeeSupplier.get());

        // 2. Anonymous Comparator vs Lambda Comparator
        List<Employee> ascSorted = sortWithAnonymousComparator(employees);
        System.out.println("Sorted Ascending (Anonymous Comparator): " + ascSorted);

        List<Employee> descSorted = sortWithLambdaComparator(employees);
        System.out.println("Sorted Descending (Lambda Expression)  : " + descSorted);

        // 3. Predicate<Employee>
        Predicate<Employee> highEarner = e -> e.getSalary() >= 75000.0;

        // 4. Function<Employee, String>
        Function<Employee, String> badgeFormatter = e -> e.getName() + " [" + e.getDepartment() + "] -> INR " + e.getSalary();

        // 5. Consumer<String> using Method Reference (System.out::println)
        Consumer<String> printer = System.out::println;

        System.out.println("\nHigh Earners (Predicate + Function + Method Reference Consumer):");
        for (Employee emp : descSorted) {
            if (highEarner.test(emp)) {
                printer.accept("  " + badgeFormatter.apply(emp));
            }
        }

        // Method reference comparator example
        employees.sort(Comparator.comparingDouble(Employee::getSalary));
        System.out.println("\nSorted via Method Reference (Employee::getSalary): " + employees.get(0));
    }
}
