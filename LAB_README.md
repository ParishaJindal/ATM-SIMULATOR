# VaultX Java Lab Syllabus Reference (Labs 1–60)

This directory (`backend/src/main/java/com/atm/labs/`) contains standalone, independently runnable Java 21 demonstrations covering **Java Lab Exercises 1–60**, cleanly isolated from VaultX's core ATM web application and production database tables.

---

## Package Structure

| Package | Focus | Lab Classes |
|---|---|---|
| `com.atm.labs.collections` | Collections & Comparators | `Student`, `StudentRecordManager` |
| `com.atm.labs.threads` | Thread Creation, Control & Lifecycle | `ThreadCreationDemo`, `ThreadControlDemo`, `ThreadLifecycleDemo` |
| `com.atm.labs.synchronization` | Synchronization & Producer–Consumer | `RaceConditionDemo`, `SynchronizedBlockDemo`, `ProducerConsumerDemo` |
| `com.atm.labs.executors` | Executors, Callable & Schedulers | `ExecutorServiceDemo`, `CallableFutureDemo` |
| `com.atm.labs.jdbc` | JDBC CRUD, Mapping & Metadata | `LabDatabaseHelper`, `JdbcConnectionDemo`, `JdbcStatementCrudDemo`, `PreparedStatementDemo`, `JdbcCrudDemo`, `ResultSetMappingDemo`, `MetadataDemo` |
| `com.atm.labs.transactions` | ACID Transactions & Rollback | `TransactionManagementDemo` |
| `com.atm.labs.functional` | Lambdas & Functional Interfaces | `Employee`, `LambdaDemo` |
| `com.atm.labs.streams` | Stream API & Collectors Analytics | `StreamApiDemo`, `CollectorsDemo` |
| `com.atm.labs.generics` | Parameterized Generics | `Box<T>` |
| `com.atm.labs.filehandling` | Buffered File I/O & Integration | `GenericsFileHandlingDemo` |

---

## Complete Lab 1–60 Syllabus Index

| Lab No. | Topic | Class Name | Key Concepts Demonstrated |
|---|---|---|---|
| **1–3** | Collections Revisit – Integrated Record Manager | `com.atm.labs.collections.StudentRecordManager` | `ArrayList`, `HashSet` uniqueness, `HashMap<Integer, Student>` lookup, Add/Display/Search/Update/Delete, `Comparator` marks sort |
| **4–6** | Creating Threads using `Thread` & `Runnable` | `com.atm.labs.threads.ThreadCreationDemo` | Subclassing `Thread`, implementing `Runnable`, calling `start()`, printing `getName()`, concurrent loops |
| **7–9** | Thread Control (`sleep()`, `join()`, `interrupt()`) | `com.atm.labs.threads.ThreadControlDemo` | Timed delays via `Thread.sleep()`, ordering via `join()`, interrupting sleeping worker via `interrupt()` |
| **10–12** | Thread Lifecycle & State Observation | `com.atm.labs.threads.ThreadLifecycleDemo` | Observing `NEW`, `RUNNABLE`, `TIMED_WAITING`, `WAITING`, `TERMINATED` via `getState()`, `setDaemon(true)`, `setPriority()` |
| **13–15** | Race Condition & `synchronized` Method | `com.atm.labs.synchronization.RaceConditionDemo` | Unsynchronized lost updates vs deterministic `synchronized` method mutual exclusion |
| **16–18** | Synchronized Block & Multiple Shared Tasks | `com.atm.labs.synchronization.SynchronizedBlockDemo` | Fine-grained `synchronized(lock)` blocks on independent tasks compared with coarse `synchronized` methods |
| **19–21** | Producer–Consumer Bounded Buffer | `com.atm.labs.synchronization.ProducerConsumerDemo` | Bounded queue with `while` guards, `wait()`, `notifyAll()`, interruption safety |
| **22–24** | `ExecutorService` & Fixed Thread Pool | `com.atm.labs.executors.ExecutorServiceDemo` | `Executors.newFixedThreadPool()`, submitting 6 `Runnable` tasks, `shutdown()`, `awaitTermination()` |
| **25–27** | `Callable`, `Future` & `ScheduledExecutorService` | `com.atm.labs.executors.CallableFutureDemo` | `Callable<Integer>` (factorial, square, sum), `Future.get()`, `ScheduledExecutorService.schedule()` |
| **28–30** | JDBC Connection & Basic `Statement` | `com.atm.labs.jdbc.JdbcConnectionDemo` | `DriverManager.getConnection()`, `Statement` DDL/INSERT/SELECT, try-with-resources |
| **31–33** | JDBC `executeQuery()` & `executeUpdate()` | `com.atm.labs.jdbc.JdbcStatementCrudDemo` | User/scripted INSERT/UPDATE/DELETE returning affected row counts, `executeQuery()` retrieval |
| **34–36** | `PreparedStatement` & Parameterized SQL | `com.atm.labs.jdbc.PreparedStatementDemo` | `?` placeholders (`setInt`, `setString`, `setDouble`), SQL injection safety vs string concatenation |
| **37–39** | Menu-Driven Console JDBC CRUD App | `com.atm.labs.jdbc.JdbcCrudDemo` | Interactive/scripted 6-option menu (`Add`, `Display All`, `Search by ID`, `Update`, `Delete`, `Exit`) |
| **40–42** | `ResultSet` Processing & Java Object Mapping | `com.atm.labs.jdbc.ResultSetMappingDemo` | Typed extraction (`getInt`, `getString`, `getDouble`) into `ArrayList<Student>` |
| **43–46** | `ResultSetMetaData` & `DatabaseMetaData` | `com.atm.labs.jdbc.MetadataDemo` | Column count/names/types + DB engine, version, JDBC driver, catalog tables |
| **47–49** | Transaction Management & `SQLException` | `com.atm.labs.transactions.TransactionManagementDemo` | `setAutoCommit(false)`, 2-step transfer, `commit()`, `rollback()`, `getSQLState()`, `getErrorCode()` |
| **50–51** | Lambda Expressions & Functional Interfaces | `com.atm.labs.functional.LambdaDemo` | Anonymous vs Lambda `Comparator`, `Predicate`, `Function`, `Consumer`, `Supplier`, method references |
| **52–55** | Stream API – Intermediate & Terminal Ops | `com.atm.labs.streams.StreamApiDemo` | `filter`, `map`, `sorted`, `distinct`, `limit`, `skip`, `count`, `min`, `max`, `findFirst`, `anyMatch`, `reduce`, loop comparison |
| **56–57** | Collectors & Stream-Based Analytics | `com.atm.labs.streams.CollectorsDemo` | `toList`, `toSet`, `joining`, `groupingBy`, `partitioningBy`, `counting`, `summarizingDouble` |
| **58–60** | Generics & Buffered File Handling Integration | `com.atm.labs.filehandling.GenericsFileHandlingDemo` & `com.atm.labs.generics.Box` | Generic `Box<T>`, CSV `BufferedReader` validation, `ArrayList` search/update, `BufferedWriter` export |

---

## Compilation and Execution Instructions

### 1. Compile Entire Project & Package Shaded JAR

```bash
mvn -f backend/pom.xml compile
mvn -f backend/pom.xml package -DskipTests
```

### 2. Run Any Lab Exercise Independently

After packaging (`backend/target/atm-simulation-system-1.0.0.jar`), run any lab class directly:

```bash
# Lab 1-3: Collections
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.collections.StudentRecordManager

# Lab 4-6, 7-9, 10-12: Multithreading
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.threads.ThreadCreationDemo
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.threads.ThreadControlDemo
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.threads.ThreadLifecycleDemo

# Lab 13-15, 16-18, 19-21: Synchronization & Producer-Consumer
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.synchronization.RaceConditionDemo
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.synchronization.SynchronizedBlockDemo
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.synchronization.ProducerConsumerDemo

# Lab 22-24, 25-27: Executors & Futures
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.executors.ExecutorServiceDemo
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.executors.CallableFutureDemo

# Lab 28-46: JDBC (passes --interactive for console prompts on 31-33 & 37-39)
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.jdbc.JdbcConnectionDemo
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.jdbc.JdbcStatementCrudDemo --interactive
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.jdbc.PreparedStatementDemo
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.jdbc.JdbcCrudDemo --interactive
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.jdbc.ResultSetMappingDemo
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.jdbc.MetadataDemo

# Lab 47-49: Transactions
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.transactions.TransactionManagementDemo

# Lab 50-60: Lambdas, Streams, Collectors, Generics & File I/O
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.functional.LambdaDemo
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.streams.StreamApiDemo
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.streams.CollectorsDemo
java -cp backend/target/atm-simulation-system-1.0.0.jar com.atm.labs.filehandling.GenericsFileHandlingDemo
```

---

## Key Method Explanations

- **`StudentRecordManager`**: `addStudent()` enforces `HashSet` uniqueness on both `rollNo` and normalized `name` before inserting into `ArrayList` and `HashMap<Integer, Student>`; `sortByMarks(boolean descending)` creates a defensive copy sorted with `Comparator.comparingDouble(Student::getMarks)`.
- **`ThreadLifecycleDemo.runLifecycleObservation()`**: Coordinates thread progression via `CountDownLatch` andIntrinsic locks so `getState()` deterministically observes `NEW`, `RUNNABLE`, `TIMED_WAITING`, `WAITING`, and `TERMINATED`.
- **`ProducerConsumerDemo.BoundedBuffer`**: Uses `while (buffer.size() == capacity) wait();` and `while (buffer.isEmpty()) wait();` inside `synchronized` methods with `notifyAll()` to handle spurious wakeups safely.
- **`PreparedStatementDemo`**: Binds user input strictly via `ps.setInt()`, `ps.setString()`, and `ps.setDouble()` so malicious SQL fragments like `' OR '1'='1` are treated as literal string data instead of executable SQL syntax.
- **`TransactionManagementDemo.executeTwoStepTransfer()`**: Disables auto-commit (`conn.setAutoCommit(false)`), runs debit + credit SQL statements, calls `conn.commit()` only when both succeed, and calls `conn.rollback()` on any `SQLException` while printing `getSQLState()`, `getErrorCode()`, and `getMessage()`.
- **`GenericsFileHandlingDemo`**: Reads CSV rows line-by-line via `Files.newBufferedReader(...)`, validates numeric ranges and column count, mutates records in `ArrayList<Student>`, and persists the updated CSV via `Files.newBufferedWriter(...)`.

---

## Sample Input & Output

### Lab 1–3 (`StudentRecordManager`)
```text
Added 101 (Aarav): true
Duplicate rollNo 101 rejected: true
Search Roll No 102: Student{rollNo=102, name='Diya Patel', course='Computer Science', marks=94.00}
Sorted by Marks Descending (Comparator):
  Student{rollNo=102, name='Diya Patel', course='Computer Science', marks=94.00}
  Student{rollNo=103, name='Kabir Verma', course='Computer Science', marks=91.50}
```

### Lab 37–39 (`JdbcCrudDemo` Menu Flow)
Input options `1 -> Add (301, Ishaan Kulkarni, Core Java, 85.0)` -> `2 -> Display All` -> `3 -> Search 301` -> `4 -> Update` -> `5 -> Delete 302` -> `6 -> Exit`:
```text
=== JDBC Student CRUD Menu ===
1. Add  2. Display All  3. Search by ID  4. Update  5. Delete  6. Exit
Choice: 1 -> Added (1 row).
Choice: 3 -> Result: Student{rollNo=301, name='Ishaan Kulkarni', course='Core Java', marks=85.00}
Choice: 6 -> Exiting CRUD Menu.
```

### Lab 47–49 (`TransactionManagementDemo`)
```text
Initial Balances -> Acc#1: 5000.00, Acc#2: 2000.00
Transaction COMMITTED successfully (1000.0 from #1 -> #2)
After Commit     -> Acc#1: 4000.00, Acc#2: 3000.00
SQLException caught -> SQLState: ... | ErrorCode: 1 | Message: ...
Transaction ROLLED BACK cleanly; no partial update persisted.
After Rollback   -> Acc#1: 4000.00, Acc#2: 3000.00
```

---

## Database Setup for JDBC Exercises

All JDBC exercises reuse VaultX's `DatabaseConnection` configuration (`backend/src/main/resources/application.properties` or environment variables `DB_URL`, `DB_USER`, `DB_PASSWORD`):
- **MySQL Mode (if running locally on `jdbc:mysql://localhost:3306/atm_simulation`)**: automatically creates `lab_students` and `lab_accounts` without touching `users`, `accounts`, or `transactions`.
- **SQLite Fallback Mode (zero setup required)**: if MySQL is unreachable, `DatabaseConnection` activates `jdbc:sqlite:atm_simulation_local.db` automatically and initializes `lab_students` and `lab_accounts` cleanly.
