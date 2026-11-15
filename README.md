# VaultX — Full-Stack ATM Simulation System

[![Java Version](https://img.shields.io/badge/Java-21%2B-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Build-Maven%203.9%2B-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![Database](https://img.shields.io/badge/Database-MySQL%20%7C%20SQLite-00758F?style=for-the-badge&logo=mysql&logoColor=white)](https://www.mysql.com/)
[![License](https://img.shields.io/badge/License-MIT-green.svg?style=for-the-badge)](LICENSE)
[![Tests](https://img.shields.io/badge/Tests-129%20Passing-success?style=for-the-badge&logo=junit5)](backend/src/test/)

**VaultX** is an enterprise-grade, full-stack ATM & Digital Banking Simulation engineered using **Core Java 21**, the built-in **Java HttpServer**, **JDBC**, and a vanilla **HTML5 / CSS3 / JavaScript** frontend.

It provides a realistic simulation of a modern Automated Teller Machine and digital banking portal, featuring multi-currency support, real-time SMS alerts, mobile OTP verification, concurrent transaction handling, spending analytics, and digital ATM receipts.

---

## Key Highlights & Architectural Principles

- **Zero Heavyweight Frameworks:** 100% pure Core Java on the backend — no Spring Boot, no Jakarta EE containers, no third-party web frameworks.
- **Pure Vanilla Frontend:** 100% semantic HTML5, modern CSS3 (with responsive custom properties for light/dark themes), and modular vanilla JavaScript. Zero React, Angular, or Vue dependencies.
- **Dual Database Persistence Engine:** Automatically connects to **MySQL 8.0+** when available, and seamlessly falls back to a persistent **embedded SQLite** database (`atm_simulation_local.db`) with zero manual setup.
- **Enterprise Financial Accuracy:** All monetary computations use `java.math.BigDecimal` with explicit `RoundingMode.HALF_EVEN` (Banker's Rounding) to prevent IEEE 754 floating-point rounding errors.
- **ACID Transaction Guarantees:** Database operations run inside strict JDBC atomic transactions with programmatic `commit()` and `rollback()` handling.

---

## Core Features

### 1. Multi-Currency Display System
- **Default Currency:** Indian Rupee (**₹ INR**).
- **Supported Currencies:** Instant switching between **INR (₹)**, **USD ($)**, **EUR (€)**, and **GBP (£)**.
- **Persistent Preference:** Selected currency preference is saved locally and dynamically formats all dashboard stats, transactions, receipts, and alert dialogues.

### 2. Real SMS Alerts & Mobile OTP Verification
- **Automated Transaction SMS:** Dispatches instantaneous SMS alerts for deposits, cash withdrawals, and peer transfers.
- **Phone Number Masking:** Securely handles Indian mobile numbers (+91) with standard masking (e.g., `+91 ******4321`).
- **Mobile OTP Verification:** 6-digit cryptographic verification codes with 5-minute expiry windows, anti-brute-force attempt limits, and resend cooldowns.
- **Mock SMS Delivery Engine:** Console-based carrier simulation for development environments without requiring third-party telecom gateway credentials.

### 3. Dual Authentication & Security Center
- **Dual Login Methods:** Access via Web Login (Registered Email + Password) or ATM Terminal (12-digit Account Number + 4-digit PIN).
- **Brute-Force Lockout:** Salted SHA-256 credential hashing with automatic account lockout after 3 consecutive failed attempts.
- **HttpOnly Cookie Sessions:** Cryptographically secure session management with `HttpOnly` and `SameSite=Lax` cookies.
- **Self-Service Security:** Update ATM PIN, reset account passwords, and manage registered mobile numbers.

### 4. Banking Operations
- **Cash Deposit:** Instant credits with atomic database updates and balance synchronization.
- **Cash Withdrawal:** Concurrency-safe cash dispensing with balance verification and overdraft prevention.
- **Inter-Account Money Transfer:** Peer-to-peer funds transfer with sender/receiver balance validation and transaction reference generation.
- **Digital ATM Receipts:** Printable and exportable ATM receipts with transaction reference codes, timestamps, and masked account details.

### 5. Transaction History & Analytics
- **Live Search & Filter:** Filter by transaction type (`DEPOSIT`, `WITHDRAWAL`, `TRANSFER`) and date ranges.
- **CSV Ledger Export:** Download statement ledgers via standard RFC 4180 CSV export.
- **Spending Analytics:** Cash flow summaries, income vs. expense ratios, and graphical transaction breakdown.

---

## Pre-seeded Demo Accounts

For immediate testing, the database includes three pre-configured accounts:

| Account Number | Holder Name | 4-Digit PIN | Default Balance | Status | Registered Mobile |
| :---: | :---: | :---: | :---: | :---: | :---: |
| `100123456789` | Alice Johnson | **1234** | ₹5,000.00 | `ACTIVE` | `+91 ******8458` |
| `100987654321` | Bob Smith | **4321** | ₹12,500.50 | `ACTIVE` | `+91 ******5432` |
| `100555666777` | Charlie Davis | **9999** | ₹250.00 | `ACTIVE` | `+91 ******6777` |

---

## Technology Stack

| Layer | Technologies |
| :--- | :--- |
| **Backend Runtime** | Java 21 LTS (OpenJDK 21+) |
| **Server Engine** | `com.sun.net.httpserver.HttpServer` (Java Standard Library) |
| **Database & ORM** | JDBC, MySQL 8.0 (`mysql-connector-j`), SQLite 3 (`sqlite-jdbc`) |
| **Build & Packaging** | Apache Maven 3.9+, Maven Shade Plugin (Self-contained Uber-JAR) |
| **Testing Suite** | JUnit 5 Jupiter, Surefire (129 Automated Unit & Integration Tests) |
| **Frontend** | HTML5, CSS3 (Custom Properties / Flexbox / Grid), Vanilla ECMAScript 2022 |
| **Security** | Salted SHA-256 Hashing, `HttpOnly` Sessions, PreparedStatements (SQL Injection Prevention) |

---

## Project Structure

```
ATM-SIMULATOR/
├── .gitignore                          # Git exclusions (credentials, databases, build artifacts)
├── README.md                           # Project documentation
├── start.sh                            # One-click startup script for macOS / Linux
├── test.sh                             # Automated test runner script
│
├── database/
│   ├── schema.sql                      # MySQL DDL relational table schema
│   └── demo_data.sql                   # Seed accounts and sample transactions
│
├── docs/
│   ├── architecture.md                 # System architecture and sequence diagrams
│   ├── syllabus_mapping.md             # Core Java concepts & Viva examination Q&A
│   └── test_cases.md                   # 14 formal test specifications
│
├── frontend/
│   ├── index.html                      # Landing page & overview
│   ├── login.html                      # Web & ATM PIN authentication portal
│   ├── signup.html                     # Account registration portal
│   ├── forgot-password.html            # Password recovery workflow
│   ├── dashboard.html                  # Main banking dashboard & balance hero
│   ├── balance.html                    # Dedicated balance enquiry
│   ├── deposit.html                    # Cash deposit interface
│   ├── withdraw.html                   # Cash withdrawal interface
│   ├── transfer.html                   # Inter-account money transfer
│   ├── transactions.html               # Transaction history & CSV export
│   ├── analytics.html                  # Spending charts & category analytics
│   ├── profile.html                    # Account profile & mobile number settings
│   ├── security.html                   # Security center (PIN & password change)
│   ├── receipt.html                    # Digital ATM printable receipt
│   │
│   ├── css/
│   │   ├── style.css                   # Global styles & design system
│   │   ├── themes.css                  # Slate & Copper (Dark) / Ivory & Copper (Light)
│   │   ├── dashboard.css               # Dashboard layout & card grids
│   │   ├── currency.css                # Currency selector styling
│   │   ├── transactions.css            # Ledger table, filter badges & search
│   │   └── responsive.css              # Breakpoints for mobile, tablet, and desktop
│   │
│   └── js/
│       ├── api.js                      # Centralized REST client (fetch API)
│       ├── auth.js                     # Authentication handler & session cookies
│       ├── currency.js                 # Multi-currency state & dynamic exchange rates
│       ├── dashboard.js                # Live balance, summaries & transaction feed
│       ├── deposit.js                  # Deposit form processing & feedback
│       ├── withdraw.js                 # Withdrawal processing & overdraft alerts
│       ├── transfer.js                 # Money transfer processing & validation
│       ├── transactions.js             # Table filtering, live search & CSV triggers
│       ├── analytics.js                # Analytics calculation & chart rendering
│       ├── security.js                 # PIN change & password management
│       ├── receipt.js                  # Receipt rendering & print handlers
│       └── validation.js               # Client-side input validation & toast notices
│
└── backend/
    ├── pom.xml                         # Maven build configuration & dependencies
    └── src/
        ├── main/
        │   ├── java/com/atm/
        │   │   ├── Main.java                        # Server entry point & route definitions
        │   │   ├── controller/                      # HTTP Handlers (Auth, Account, Transactions, Profile, etc.)
        │   │   ├── service/                         # Business Logic (ATMService, TransferService, SmsService, etc.)
        │   │   ├── repository/                      # JDBC Data Access Objects
        │   │   ├── model/                           # Domain Entities (BankAccount, Customer, Transaction, etc.)
        │   │   ├── database/                        # DatabaseConnection & dual-engine fallback
        │   │   ├── exception/                       # Custom exception hierarchy
        │   │   └── util/                            # Security, SessionManager, JsonUtil, CsvExporter
        │   └── resources/
        │       └── application.properties           # Server port & database properties
        └── test/
            └── java/com/atm/                        # 129 automated unit, integration, and concurrency tests
```

---

## Installation & Setup

### Prerequisites
- **Java Development Kit (JDK) 21 or higher**: [Download OpenJDK 21](https://adoptium.net/)
- **Apache Maven 3.8+**: [Download Maven](https://maven.apache.org/download.cgi)
- **Git**: [Download Git](https://git-scm.com/)
- *(Optional)* **MySQL 8.0+**: If MySQL is not running locally, VaultX automatically initializes an embedded SQLite database.

---

### Step 1: Clone the Repository
```bash
git clone https://github.com/ParishaJindal/ATM-SIMULATOR.git
cd ATM-SIMULATOR
```

### Step 2: Build the Application
Compile the source code and run the 129 automated unit and concurrency tests:
```bash
cd backend
mvn clean test
```

### Step 3: Run the Server

#### Option A: Using Maven
```bash
mvn exec:java
```

#### Option B: Using the Executable Uber-JAR
```bash
mvn package -DskipTests
java -jar target/atm-simulation-system-1.0.0.jar
```

#### Option C: Using the Shell Script (macOS / Linux)
From the root directory:
```bash
chmod +x start.sh
./start.sh
```

### Step 4: Access the Web Portal
Open your web browser and navigate to:
```
http://localhost:8080
```

---

## Database Configuration (Optional MySQL)

By default, VaultX initializes an embedded SQLite database (`atm_simulation_local.db`) in the root directory. To connect to an external MySQL server:

1. Create the database and import schemas:
   ```bash
   mysql -u root -p < database/schema.sql
   mysql -u root -p < database/demo_data.sql
   ```

2. Provide database credentials via environment variables or edit `backend/src/main/resources/application.properties`:
   ```bash
   export DB_URL="jdbc:mysql://localhost:3306/atm_simulation?useSSL=false&serverTimezone=UTC&createDatabaseIfNotExist=true"
   export DB_USER="root"
   export DB_PASSWORD="your_password"
   ```

---

## Multithreading Concurrency Verification

VaultX contains dedicated concurrency simulation tests ensuring that simultaneous deposits, withdrawals, and transfers from multiple ATM terminals do not cause race conditions:

```bash
cd backend
mvn test -Dtest=ConcurrencyTest
```

Expected diagnostic output:
```text
==========================================================
   RUNNING CONCURRENT BANKING TRANSACTIONS SIMULATION    
==========================================================
Created Test Account: 999000111222 with Initial Balance: ₹1,000.00
[Thread pool-1-thread-1] Deposit #1 (+₹100.00) complete.
[Thread pool-1-thread-2] Withdrawal #1 (-₹50.00) complete.
...
All 20 concurrent transactions completed successfully.
----------------------------------------------------------
Expected Final Balance : ₹1,500.00
Actual Database Balance: ₹1,500.00
----------------------------------------------------------
>>> SUCCESS! Concurrency test passed without any race conditions! <<<
```

---

## REST API Specification

| Method | Endpoint | Description | Auth Required |
| :--- | :--- | :--- | :---: |
| `POST` | `/api/auth/login` | Authenticate account number & 4-digit PIN | No |
| `POST` | `/api/auth/web-login` | Authenticate email address & password | No |
| `POST` | `/api/auth/signup` | Register new account and bank profile | No |
| `POST` | `/api/auth/logout` | Terminate session & clear cookies | Yes |
| `GET` | `/api/auth/check` | Verify current session status | Yes |
| `GET` | `/api/account/balance` | Retrieve verified real-time balance | Yes |
| `POST` | `/api/account/deposit` | Atomically deposit funds | Yes |
| `POST` | `/api/account/withdraw` | Atomically withdraw cash | Yes |
| `POST` | `/api/transfer` | Execute peer-to-peer money transfer | Yes |
| `GET` | `/api/transactions` | Fetch sorted transaction history | Yes |
| `GET` | `/api/transactions/summary`| Aggregate income, expenses, and net cashflow | Yes |
| `GET` | `/api/transactions/export` | Download transaction statement as CSV | Yes |
| `GET` | `/api/analytics` | Retrieve spending analytics by category | Yes |
| `POST` | `/api/security/change-pin` | Update ATM card PIN | Yes |
| `POST` | `/api/security/change-password` | Update web portal password | Yes |
| `POST` | `/api/profile/update-phone` | Initiate mobile number update | Yes |
| `POST` | `/api/profile/verify-phone-otp` | Verify OTP for phone number update | Yes |

---

## Academic Information

- **Course:** Programming in Java (25CSE0202)
- **Institution:** Chitkara University
- **Author:** Parisha Jindal

---

## License

This project is licensed under the MIT License — see the [LICENSE](LICENSE) file for details.
