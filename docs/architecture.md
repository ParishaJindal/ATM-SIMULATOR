# System Architecture & Technical Specifications

**Project:** Full-Stack ATM Simulation System  
**Course:** Programming in Java (25CSE0202)  
**Architecture Paradigm:** Multi-Tier Clean Architecture with Built-in Java HttpServer & JDBC  

---

## 1. System Overview & Component Hierarchy

The ATM Simulation System is structured into strict horizontal tiers ensuring separation of concerns:

```mermaid
flowchart TD
    subgraph FrontendTier["Frontend Presentation Tier (Vanilla Web)"]
        UI["HTML5 UI (index, login, dashboard, balance, deposit, withdraw, transactions)"]
        CSS["CSS3 Styling (Charcoal Theme & Emerald Accents)"]
        JS["Vanilla JS Modules (api.js, auth.js, dashboard.js, validation.js)"]
        UI --- CSS
        UI --- JS
    end

    subgraph ControllerTier["REST HTTP Tier (com.atm.controller)"]
        HTTPServer["Java Built-in HttpServer (:8080)"]
        StaticFileHandler["StaticFileHandler (MIME, Security Path Check)"]
        AuthHandler["AuthHandler (/api/auth)"]
        AccountHandler["AccountHandler (/api/account)"]
        TransactionHandler["TransactionHandler (/api/transactions)"]
        HTTPServer --> StaticFileHandler
        HTTPServer --> AuthHandler
        HTTPServer --> AccountHandler
        HTTPServer --> TransactionHandler
    end

    subgraph ServiceTier["Domain Logic Tier (com.atm.service)"]
        AuthService["AuthenticationService (Salted Hash, 3-Strike Lockout)"]
        ATMService["ATMService (Deposit, Withdraw, Balance Check, Concurrency Lock)"]
        TxService["TransactionService (Stream API Analytics, CSV Export)"]
        AuthHandler --> AuthService
        AccountHandler --> ATMService
        TransactionHandler --> TxService
    end

    subgraph RepositoryTier["Data Access Tier (com.atm.repository)"]
        AccountRepo["AccountRepository (implements Repository<BankAccount, Long>)"]
        TxRepo["TransactionRepository (implements Repository<Transaction, Long>)"]
        AuthService --> AccountRepo
        ATMService --> AccountRepo
        ATMService --> TxRepo
        TxService --> TxRepo
    end

    subgraph DatabaseTier["Persistence Tier (JDBC Engine)"]
        DBC["DatabaseConnection (DriverManager, Connection Pooling)"]
        MySQL[("Primary Engine: MySQL Database (atm_simulation)")]
        SQLite[("Fallback Engine: SQLite Persistent Local File")]
        AccountRepo --> DBC
        TxRepo --> DBC
        DBC --> MySQL
        DBC -.->|Auto-fallback if offline| SQLite
    end

    JS -->|HTTP fetch / JSON / Cookies| HTTPServer
```

---

## 2. Sequence Diagram: Atomic Cash Withdrawal Flow

The diagram below details the end-to-end execution of a cash withdrawal, illustrating validation, synchronized locking, JDBC transactional commit/rollback, and receipt delivery:

```mermaid
sequenceDiagram
    autonumber
    actor User as Customer / Browser
    participant JS as Frontend (withdraw.js)
    participant Ctrl as AccountHandler
    participant Svc as ATMService
    participant Repo as AccountRepository
    participant TxRepo as TransactionRepository
    participant DB as MySQL / SQLite

    User->>JS: Enter $200.00 & Click 'Dispense Cash'
    JS->>JS: Validate format and local balance
    JS->>Ctrl: POST /api/account/withdraw {amount: 200.00} [Cookie: ATM_SESSION_ID]
    Ctrl->>Ctrl: Verify session token from SessionManager
    Ctrl->>Svc: withdraw(accountId, 200.00)
    
    rect rgb(20, 30, 45)
        Note over Svc: Acquire synchronized account lock
        Svc->>DB: conn.setAutoCommit(false)
        Svc->>Repo: findById(accountId)
        Repo->>DB: SELECT * FROM accounts WHERE account_id = ?
        DB-->>Repo: BankAccount {balance: 5000.00}
        Repo-->>Svc: BankAccount instance
        
        alt Balance >= Amount
            Svc->>Svc: WithdrawalTransaction.applyToBalance(5000.00) -> 4800.00
            Svc->>Repo: updateBalanceWithConnection(conn, accountId, 4800.00)
            Repo->>DB: UPDATE accounts SET balance = 4800.00 WHERE account_id = ?
            Svc->>TxRepo: saveWithConnection(conn, withdrawalTx)
            TxRepo->>DB: INSERT INTO transactions (...) VALUES (...)
            Svc->>DB: conn.commit()
            Svc-->>Ctrl: Transaction record (#TXN-7)
            Ctrl-->>JS: HTTP 200 OK {success: true, newBalance: 4800.00, txId: 7}
            JS->>User: Display Cash Dispensed Modal & Sound
        else Balance < Amount
            Svc->>DB: conn.rollback()
            Svc-->>Ctrl: throw InsufficientBalanceException
            Ctrl-->>JS: HTTP 400 Bad Request {error: "Insufficient balance"}
            JS->>User: Display Red Error Alert Toast
        end
        Note over Svc: Release synchronized account lock
    end
```

---

## 3. Database Entity Relationship (ER) Diagram

```mermaid
erDiagram
    ACCOUNTS {
        BIGINT account_id PK "Auto Increment"
        VARCHAR account_number UK "Unique 12-digit number"
        VARCHAR holder_name "Full customer name"
        VARCHAR pin_hash "Salted SHA-256 hash (salt:hash)"
        DECIMAL balance "Scale (15,2) non-negative"
        VARCHAR account_status "'ACTIVE', 'LOCKED', 'SUSPENDED'"
        INT failed_attempts "Consecutive failed PIN count"
        TIMESTAMP locked_until "Null or lock expiry timestamp"
        TIMESTAMP created_at "Account registration date"
    }

    TRANSACTIONS {
        BIGINT transaction_id PK "Auto Increment"
        BIGINT account_id FK "References ACCOUNTS(account_id)"
        VARCHAR transaction_type "'DEPOSIT', 'WITHDRAWAL', 'TRANSFER'"
        DECIMAL amount "Positive monetary sum"
        DECIMAL balance_after "Ledger balance following transaction"
        VARCHAR status "'SUCCESS', 'FAILED', 'REVERSED'"
        TIMESTAMP created_at "Audit record timestamp"
    }

    ACCOUNTS ||--o{ TRANSACTIONS : "1 to Many (owns audit logs)"
```

---

## 4. Security Architecture

1. **Password & PIN Hashing:**
   - Raw PINs are never stored or logged in plain text.
   - `PasswordHasher` generates a 16-byte cryptographically secure random salt using `SecureRandom`.
   - The salt and PIN are digested using `SHA-256`.
   - Format: `<32-char-salt-hex>:<64-char-sha256-hex>`.
   - PIN verification uses `MessageDigest.isEqual` to perform constant-time comparison, defeating timing attacks.

2. **Session Security:**
   - Authenticated sessions are issued server-side using 256-bit random tokens.
   - Cookies are configured with:
     - `HttpOnly`: Inaccessible to client JavaScript via `document.cookie` (mitigates XSS token exfiltration).
     - `SameSite=Lax`: Mitigates Cross-Site Request Forgery (CSRF).
     - `Path=/`: Scoped to entire banking portal.
     - `Max-Age=1800`: 30-minute idle session timeout.
   - No credentials or authentication tokens are stored in `localStorage` or `sessionStorage`.

3. **Rate Limiting & Account Lockout:**
   - Accounts track `failed_attempts`.
   - Upon the 3rd consecutive incorrect PIN, the account is locked (`account_status = 'LOCKED'`).
   - Subsequent attempts reject immediately with HTTP 403 Forbidden without database query computation.

4. **Directory Traversal Defense:**
   - `StaticFileHandler` normalizes incoming URIs using `java.nio.file.Path.normalize()`.
   - Validates that target canonical file paths reside strictly within the designated `frontend/` directory, preventing `../` traversal attacks.

