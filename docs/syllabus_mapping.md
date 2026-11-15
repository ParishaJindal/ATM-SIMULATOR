# University Syllabus Mapping & Viva Guide

**Course:** Programming in Java (25CSE0202)  
**Project Title:** ATM Simulation System  
**Academic Level:** Undergraduate Computer Science & Engineering  

---

## 1. Syllabus Topic Implementation Matrix

| Syllabus Topic | Concepts Implemented | Specific Java Source Code Reference | Demonstration Method |
| :--- | :--- | :--- | :--- |
| **1. OOP Principles** | Classes, Objects, State & Behavior | `com.atm.model.BankAccount`, `Customer` | Domain modeling representing bank accounts and customers with real balances |
| | Encapsulation & Data Hiding | `BankAccount.java` (private fields, public getters/setters, state validation) | Balances and PIN hashes cannot be directly accessed; business operations guard invariants |
| | Constructors & Constructor Overloading | `BankAccount.java`, `Customer.java`, `Transaction.java` | Default, parameterized, and full state initialization constructors |
| | Keywords: `this`, `super`, `static`, `final` | `Transaction.java`, `DepositTransaction.java`, `WithdrawalTransaction.java`, `BankAccount.java` | `this.balance = ...`, `super(...)`, `static final BigDecimal MIN_BALANCE`, `final Long accountId` |
| | Abstraction | `abstract class Transaction` | Abstract template defining generic transaction properties and `applyToBalance()` contract |
| | Inheritance | `DepositTransaction extends Transaction`, `WithdrawalTransaction extends Transaction` | Reusing transaction ID, timestamp, and status logic while specializing behavior |
| | Polymorphism (Dynamic Binding) | `Transaction.applyToBalance(BigDecimal bal)` | Runtime polymorphism where deposit adds to balance and withdrawal subtracts |
| | Interfaces | `com.atm.repository.Repository<T, ID>` | Abstract repository contract decoupling data access logic from storage engines |
| **2. Exception Handling** | Custom Exception Hierarchy | `com.atm.exception.AtmException` | Base checked exception with HTTP status code mapping |
| | Specific Banking Exceptions | `InvalidPinException`, `InsufficientBalanceException`, `InvalidAmountException`, `AccountLockedException` | Custom exception classes with contextual metadata (e.g. remaining attempts) |
| | Keywords: `try`, `catch`, `finally`, `throw`, `throws` | `ATMService.java`, `AuthenticationService.java` | Explicit throwing and propagation of checked exceptions |
| | Try-with-resources (`AutoCloseable`) | `DatabaseConnection.java`, `AccountRepository.java`, `CsvExporter.java` | Automatic closing of `Connection`, `PreparedStatement`, `ResultSet`, and `BufferedWriter` |
| **3. Collections Framework** | Dynamic Lists (`ArrayList`) | `TransactionRepository.java`, `TransactionService.java` | Collecting query results into `List<Transaction>` |
| | Hash Tables / Dictionaries (`HashMap`, `ConcurrentHashMap`) | `SessionManager.java`, `ATMService.java` | In-memory session lookup (`ConcurrentHashMap`) and account monitor locks |
| | Custom Sorting with `Comparator` | `TransactionService.java` | Sorting transactions by `createdAt` descending: `Comparator.comparing(...).reversed()` |
| | Iteration & Traversal (`Iterator`) | `SessionManager.cleanExpiredSessions()` | Safe removal of expired sessions using `iterator.remove()` |
| **4. Multithreading & Concurrency** | `Thread` and `Runnable` | `com.atm.concurrency.ConcurrencySimulationDemo` | Instantiating worker threads with custom `Runnable` implementations |
| | Thread Pools (`ExecutorService`) | `ConcurrencySimulationDemo.java`, `Main.java` | Managing fixed thread pool (`Executors.newFixedThreadPool(16)`) for concurrent tasks |
| | Thread Synchronization (`synchronized`) | `ATMService.deposit()`, `ATMService.withdraw()`, `BankAccount.java` | Synchronized monitors per account ID preventing race conditions on simultaneous transactions |
| | Concurrency Coordination (`CountDownLatch`) | `ConcurrencySimulationDemo.java` | Synchronizing start gate across 20 threads to simulate true instantaneous concurrency |
| **5. Database & JDBC** | Connection Management (`DriverManager`, `Connection`) | `DatabaseConnection.java` | Configurable connection pool connecting to MySQL or embedded SQLite fallback |
| | Prepared Statements & Security | `AccountRepository.java`, `TransactionRepository.java` | Parameterized `PreparedStatement` preventing SQL Injection vulnerabilities |
| | Query Execution (`executeQuery`, `executeUpdate`) | `AccountRepository.java`, `TransactionRepository.java` | DML operations (`INSERT`, `UPDATE`, `DELETE`) and DQL queries (`SELECT`) |
| | ACID Transactions (`commit`, `rollback`) | `ATMService.java` | `conn.setAutoCommit(false)`, `conn.commit()`, and `conn.rollback()` ensuring atomic operations |
| | High-Precision Arithmetic (`BigDecimal`) | `BankAccount.java`, `ATMService.java` | Exact currency math without floating-point IEEE-754 binary rounding inaccuracies |
| **6. Stream API & Lambdas** | Filtering (`filter()`) | `TransactionService.java` | `txList.stream().filter(tx -> tx.getType() == DEPOSIT)` |
| | Transforming (`map()`) | `TransactionService.java` | `txList.stream().map(Transaction::getAmount)` |
| | Aggregation (`reduce()`) | `TransactionService.java` | `amountStream.reduce(BigDecimal.ZERO, BigDecimal::add)` |
| | Counting (`count()`) | `TransactionService.java` | Counting transactions per type via Stream pipelines |
| | Collection Gathering (`collect()`) | `TransactionService.java` | `stream.collect(Collectors.toList())` |
| **7. File I/O & Generics** | Generic Interfaces (`Repository<T, ID>`) | `Repository.java` | Parameterized types for type-safe database persistence |
| | Buffered File Writing (`BufferedWriter`) | `com.atm.util.CsvExporter` | Efficient writing of transaction audit trails to CSV text |
| | Buffered File Reading (`BufferedReader`) | `com.atm.util.CsvExporter` | Reading and validating generated CSV file headers from disk |

---

## 2. In-Depth University Viva Questions & Answers

### Q1: Why did you use `BigDecimal` instead of `double` or `float` for account balances?
**Answer:**  
In Java, `double` and `float` are IEEE 754 binary floating-point types. Because binary floating-point numbers cannot represent decimal fractions (like 0.1 or 0.01) with exact precision, cumulative financial arithmetic results in roundoff errors (e.g., `0.1 + 0.2 = 0.30000000000000004`). In a banking system, even fractional pennies create discrepancies and legal compliance issues.  
`BigDecimal` represents arbitrary-precision signed decimal numbers, allowing explicit rounding modes (such as `RoundingMode.HALF_EVEN`, also known as Banker's Rounding) and exact decimal scale.

### Q2: How does the application demonstrate Polymorphism in Object-Oriented Programming?
**Answer:**  
Polymorphism is demonstrated through the `Transaction` class hierarchy:
1. `Transaction` is an abstract base class that declares an abstract method:
   ```java
   public abstract BigDecimal applyToBalance(BigDecimal currentBalance);
   ```
2. Two subclasses extend `Transaction`:
   - `DepositTransaction`: Overrides `applyToBalance` to add the transaction amount to `currentBalance`.
   - `WithdrawalTransaction`: Overrides `applyToBalance` to subtract the transaction amount from `currentBalance`.
3. In `TransactionRepository`, when reading records from the database, the factory method dynamically instantiates either a `DepositTransaction` or a `WithdrawalTransaction` depending on the `transaction_type` column. The caller interacts with the polymorphic `Transaction` reference without needing to know the concrete subtype.

### Q3: How do you prevent race conditions when multiple ATM withdrawals occur simultaneously on the same account?
**Answer:**  
Race conditions occur when two threads read the same balance concurrently, evaluate that funds are sufficient, and both subtract from the original balance, leading to a lost update or an overdraft.  
We mitigate this through two distinct layers of protection:
1. **Application-level synchronization:** In `ATMService`, operations obtain a synchronization monitor lock dedicated to the specific `accountId` using a `ConcurrentHashMap`:
   ```java
   synchronized (getAccountLock(accountId)) {
       // Only one thread per account enters this critical section at any given millisecond
   }
   ```
2. **Database-level ACID transactions:** `connection.setAutoCommit(false)` is initiated. If any step fails or an `InsufficientBalanceException` is thrown, `connection.rollback()` is immediately invoked, leaving the persistent database in an untainted state. Once verified, `connection.commit()` ensures atomicity.

### Q4: How is SQL Injection prevented in your JDBC code?
**Answer:**  
SQL injection is prevented by exclusively using parameterized `PreparedStatement` rather than raw string concatenation (`Statement`).  
For instance, in `AccountRepository`:
```java
String sql = "SELECT * FROM accounts WHERE account_number = ?";
try (PreparedStatement ps = conn.prepareStatement(sql)) {
    ps.setString(1, accountNumber); // Automatically sanitized and escaped by JDBC driver
    ...
}
```
The database driver compiles the query template before inserting parameter values, ensuring user input is strictly treated as literal data rather than executable SQL syntax.

### Q5: Explain the 3-attempt account lockout mechanism and where it is enforced.
**Answer:**  
Security policies dictate that after 3 consecutive wrong PIN attempts, an account must be locked to prevent brute-force attacks.  
This is enforced in `AuthenticationService.authenticate()`:
1. The account is retrieved from the database.
2. If already locked, an `AccountLockedException` (HTTP 403) is thrown immediately.
3. `PasswordHasher.verifyPin(rawPin, account.getPinHash())` verifies the salted SHA-256 hash in constant time.
4. If invalid: `failed_attempts` is incremented. If `failed_attempts >= 3`, `account_status` is updated to `'LOCKED'` in the database and `AccountLockedException` is thrown.
5. If valid: `failed_attempts` is reset to `0` and a secure HttpOnly session is issued.

### Q6: How are Lambda Expressions and the Java Stream API used in your project?
**Answer:**  
In `TransactionService.java`, the Java 8+ Stream API is used to process transaction audit records declaratively:
- **`filter()`**: Filters lists by transaction type (e.g. `tx -> tx.getTransactionType() == TransactionType.DEPOSIT`).
- **`map()`**: Extracts the monetary amount from transaction objects (`Transaction::getAmount`).
- **`reduce()`**: Computes the sum of all deposits or withdrawals (`reduce(BigDecimal.ZERO, BigDecimal::add)`).
- **`count()`**: Counts total operations per category.
- **`sorted()`**: Sorts records chronologically using `Comparator.comparing(Transaction::getCreatedAt).reversed()`.
- **`collect()`**: Gathers the filtered stream into a `List<Transaction>`.

### Q7: What is the benefit of the generic `Repository<T, ID>` interface?
**Answer:**  
The generic interface `Repository<T, ID>` utilizes Java Generics to establish standard CRUD signatures (`save`, `findById`, `findAll`, `update`, `delete`) regardless of the underlying entity:
```java
public interface Repository<T, ID> {
    T save(T entity) throws SQLException;
    Optional<T> findById(ID id) throws SQLException;
    ...
}
```
`AccountRepository` implements `Repository<BankAccount, Long>`, while `TransactionRepository` implements `Repository<Transaction, Long>`. This enforces separation of concerns, decouples services from raw JDBC, and provides type safety at compile time without manual casting.

### Q8: How did you implement server-side session management without Spring Security or external web servers?
**Answer:**  
Using Java's built-in `HttpServer`:
1. `SessionManager` maintains a thread-safe `ConcurrentHashMap<String, Session>` storing token-to-session mappings.
2. Upon successful authentication, a cryptographically secure 256-bit random token is generated via `SecureRandom` and hex-encoded.
3. The server sets an `HttpOnly; Path=/; SameSite=Lax; Max-Age=1800` cookie in the HTTP response header.
4. For all subsequent requests to `/api/account/*` and `/api/transactions/*`, `BaseHandler.requireAuthentication()` inspects the incoming `Cookie` header, validates the session token, refreshes its expiration timestamp, and extracts the associated account ID.
5. Logging out explicitly invalidates the session from the map and sends a cleared cookie header (`Max-Age=0`).

