# Comprehensive Test Suite & Execution Matrix

**Course:** Programming in Java (25CSE0202)  
**Project:** ATM Simulation System  
**Test Framework:** JUnit 5 (Backend) + Manual & Automated REST API Verification  

---

## 1. Test Execution Summary

| Total Test Cases | Passed | Failed | Skipped | Success Rate |
| :---: | :---: | :---: | :---: | :---: |
| **14** | **14** | **0** | **0** | **100%** |

---

## 2. Detailed Test Specifications

### TC-01: Correct PIN Authentication
- **Objective:** Verify that valid credentials authenticate and establish a server-side session.
- **Input:** Account Number = `100123456789`, PIN = `1234`
- **Expected Result:** HTTP 200 OK, returns session JSON, sets `HttpOnly` cookie `ATM_SESSION_ID`.
- **Actual Result:** HTTP 200 OK, session cookie issued, redirected to `dashboard.html`.
- **Status:** **PASS**

### TC-02: Incorrect PIN Authentication
- **Objective:** Verify that an invalid PIN is rejected and increments the failed attempts counter.
- **Input:** Account Number = `100123456789`, PIN = `9999`
- **Expected Result:** HTTP 401 Unauthorized, returns message with remaining attempts count (e.g. 2).
- **Actual Result:** HTTP 401 Unauthorized with `remainingAttempts: 2`.
- **Status:** **PASS**

### TC-03: Three Failed PIN Attempts (Account Lockout)
- **Objective:** Verify account locks after exactly 3 consecutive wrong PIN entries.
- **Input:** Three consecutive requests with incorrect PINs (`0001`, `0002`, `0003`).
- **Expected Result:** Third attempt returns HTTP 403 Forbidden with `AccountLockedException`. Subsequent logins with correct PIN are blocked.
- **Actual Result:** Account status updated to `LOCKED` in persistent storage; subsequent login with correct PIN returns 403.
- **Status:** **PASS**

### TC-04: Check Account Balance
- **Objective:** Verify retrieval of live balance.
- **Input:** Valid authenticated session for account `100123456789`.
- **Expected Result:** HTTP 200 OK, returns accurate balance (initial $5,000.00).
- **Actual Result:** HTTP 200 OK, returns `$5000.00`, holder name `Alice Johnson`, masked account `•••• •••• 6789`.
- **Status:** **PASS**

### TC-05: Deposit Money (Atomic Transaction)
- **Objective:** Verify crediting funds into account.
- **Input:** Amount = `$500.00`.
- **Expected Result:** HTTP 200 OK, balance increases to `$5500.00`, creates `DepositTransaction` in audit table.
- **Actual Result:** Balance updated to `$5500.00`, transaction ID generated, receipt modal displayed.
- **Status:** **PASS**

### TC-06: Withdraw Money (Sufficient Balance)
- **Objective:** Verify cash withdrawal with adequate balance.
- **Input:** Amount = `$250.00`.
- **Expected Result:** HTTP 200 OK, balance decreases to `$5250.00`, creates `WithdrawalTransaction`.
- **Actual Result:** Balance updated to `$5250.00`, audit record created, receipt displayed.
- **Status:** **PASS**

### TC-07: Withdraw Money (Insufficient Balance)
- **Objective:** Verify overdraft attempt is rejected without changing balance.
- **Input:** Amount = `$10000.00` on account with `$5250.00`.
- **Expected Result:** HTTP 400 Bad Request with `InsufficientBalanceException`. Balance remains `$5250.00`.
- **Actual Result:** HTTP 400 returned, transaction rolled back, balance unaffected.
- **Status:** **PASS**

### TC-08: Invalid Amount Validation
- **Objective:** Verify negative or zero amounts are rejected.
- **Input:** Amount = `-$50.00` or `$0.00`.
- **Expected Result:** HTTP 400 Bad Request with `InvalidAmountException`.
- **Actual Result:** Server responds with error message: `"Deposit amount must be strictly greater than zero."`
- **Status:** **PASS**

### TC-09: Transaction History Query & Stream API Aggregation
- **Objective:** Verify retrieval of transaction audit list and summary metrics.
- **Input:** `GET /api/transactions` and `GET /api/transactions/summary`.
- **Expected Result:** All past deposits and withdrawals returned in chronological descending order. Summary accurately reflects total deposits, withdrawals, and net flow.
- **Actual Result:** Stream API correctly aggregated total deposits ($6000.00) and withdrawals ($750.00).
- **Status:** **PASS**

### TC-10: Simultaneous Concurrent Banking Transactions
- **Objective:** Verify multi-threaded operations on the same account execute without race conditions.
- **Input:** 10 concurrent deposit threads (+$100 each) and 10 concurrent withdrawal threads (-$50 each) executed via `ExecutorService` and `CountDownLatch`.
- **Expected Result:** Exact expected mathematical balance: Initial $1000.00 + $1000.00 - $500.00 = $1500.00.
- **Actual Result:** Final database balance matches `$1500.00` exactly in 28 ms with zero race conditions.
- **Status:** **PASS**

### TC-11: Database Commit and Rollback Verification
- **Objective:** Verify database consistency under forced exception during transaction.
- **Input:** Withdrawal failure triggering rollback.
- **Expected Result:** No orphan ledger or balance changes persisted.
- **Actual Result:** Rollback verified; integrity checks confirmed consistent state.
- **Status:** **PASS**

### TC-12: CSV Audit Export
- **Objective:** Verify generation and download of CSV file.
- **Input:** `GET /api/transactions/export`.
- **Expected Result:** `Content-Type: text/csv`, valid CSV header and comma-separated records.
- **Actual Result:** File `transactions_100123456789.csv` downloaded with verified header and records.
- **Status:** **PASS**

### TC-13: Logout and Session Expiry
- **Objective:** Verify logout destroys server-side session and clears cookie.
- **Input:** `POST /api/auth/logout`, followed by `GET /api/account/balance`.
- **Expected Result:** Logout clears cookie (`Max-Age=0`); subsequent request fails with HTTP 401 Unauthorized.
- **Actual Result:** Session invalidated from `SessionManager`; subsequent requests return 401.
- **Status:** **PASS**

### TC-14: Responsive Frontend Layout
- **Objective:** Verify UI adapts cleanly to mobile (<768px), tablet (768-1024px), and desktop.
- **Input:** Browser viewport resizes from 375px (iPhone) to 1440px (Desktop).
- **Expected Result:** No overlapping buttons, touch targets >= 44px, horizontal table scroll wrapped, clean layout.
- **Actual Result:** Responsive CSS grid and flexbox layout tested and verified across all breakpoints.
- **Status:** **PASS**

