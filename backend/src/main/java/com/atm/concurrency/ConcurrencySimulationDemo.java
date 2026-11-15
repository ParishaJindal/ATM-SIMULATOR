package com.atm.concurrency;

import com.atm.database.DatabaseConnection;
import com.atm.model.BankAccount;
import com.atm.repository.AccountRepository;
import com.atm.service.ATMService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Statement;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * Concurrency Demonstration simulating simultaneous banking transactions.
 * Demonstrates: Thread, Runnable, ExecutorService, synchronized blocks,
 * CountDownLatch, Race Condition prevention, and Thread-Safe execution.
 */
public class ConcurrencySimulationDemo {

    private static final Logger LOGGER = Logger.getLogger(ConcurrencySimulationDemo.class.getName());

    /**
     * Executes the concurrency test suite and returns true if all assertions succeed.
     */
    public static boolean runSimulation() {
        System.out.println("==========================================================");
        System.out.println("   RUNNING CONCURRENT BANKING TRANSACTIONS SIMULATION    ");
        System.out.println("==========================================================");

        DatabaseConnection.initializeDatabase();
        AccountRepository accountRepo = new AccountRepository();
        ATMService atmService = new ATMService();

        try {
            // Create a dedicated isolated test account
            String testAccNum = "999000111222";
            // Clean up any previous test account
            try (Connection conn = DatabaseConnection.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.executeUpdate("DELETE FROM transactions WHERE account_id IN (SELECT account_id FROM accounts WHERE account_number = '" + testAccNum + "')");
                stmt.executeUpdate("DELETE FROM accounts WHERE account_number = '" + testAccNum + "'");
            }

            BigDecimal initialBalance = new BigDecimal("1000.00").setScale(2, RoundingMode.HALF_EVEN);
            BankAccount testAccount = new BankAccount(
                    null,
                    testAccNum,
                    "Concurrent Test User",
                    "dummy:hash",
                    initialBalance
            );
            testAccount = accountRepo.save(testAccount);
            final Long accountId = testAccount.getAccountId();

            System.out.println("Created Test Account: " + testAccNum + " with Initial Balance: ₹" + initialBalance);

            int numberOfDeposits = 10;
            BigDecimal depositAmount = new BigDecimal("100.00");
            int numberOfWithdrawals = 10;
            BigDecimal withdrawalAmount = new BigDecimal("50.00");

            int totalTasks = numberOfDeposits + numberOfWithdrawals;
            CountDownLatch startGate = new CountDownLatch(1);
            CountDownLatch endGate = new CountDownLatch(totalTasks);

            // ExecutorService managing thread pool
            ExecutorService executor = Executors.newFixedThreadPool(16);

            // 1. Submit simultaneous Deposit Runnables
            for (int i = 0; i < numberOfDeposits; i++) {
                final int opId = i + 1;
                Runnable depositTask = new Runnable() {
                    @Override
                    public void run() {
                        try {
                            startGate.await(); // Synchronize all threads to start at the exact same instant
                            atmService.deposit(accountId, depositAmount);
                            System.out.println("[Thread " + Thread.currentThread().getName() + "] Deposit #" + opId + " (+₹" + depositAmount + ") complete.");
                        } catch (Exception e) {
                            System.err.println("Deposit error: " + e.getMessage());
                        } finally {
                            endGate.countDown();
                        }
                    }
                };
                executor.submit(depositTask);
            }

            // 2. Submit simultaneous Withdrawal Runnables using custom Thread wrapper
            for (int i = 0; i < numberOfWithdrawals; i++) {
                final int opId = i + 1;
                Runnable withdrawalTask = () -> {
                    try {
                        startGate.await(); // Wait for green light
                        atmService.withdraw(accountId, withdrawalAmount);
                        System.out.println("[Thread " + Thread.currentThread().getName() + "] Withdrawal #" + opId + " (-₹" + withdrawalAmount + ") complete.");
                    } catch (Exception e) {
                        System.err.println("Withdrawal error: " + e.getMessage());
                    } finally {
                        endGate.countDown();
                    }
                };
                executor.submit(withdrawalTask);
            }

            long startTime = System.currentTimeMillis();
            // Release the latch! All threads execute concurrently
            startGate.countDown();

            // Wait for all threads to finish
            boolean finished = endGate.await(10, TimeUnit.SECONDS);
            executor.shutdown();

            long duration = System.currentTimeMillis() - startTime;
            System.out.println("All 20 concurrent transactions completed in " + duration + " ms.");

            // Verify final balance
            BigDecimal finalBalance = atmService.checkBalance(accountId);

            // Expected calculation:
            // 1000 + (10 * 100) - (10 * 50) = 1000 + 1000 - 500 = 1500.00
            BigDecimal expectedBalance = initialBalance
                    .add(depositAmount.multiply(BigDecimal.valueOf(numberOfDeposits)))
                    .subtract(withdrawalAmount.multiply(BigDecimal.valueOf(numberOfWithdrawals)))
                    .setScale(2, RoundingMode.HALF_EVEN);

            System.out.println("----------------------------------------------------------");
            System.out.println("Expected Final Balance : ₹" + expectedBalance);
            System.out.println("Actual Database Balance: ₹" + finalBalance);
            System.out.println("----------------------------------------------------------");

            if (finalBalance.compareTo(expectedBalance) == 0) {
                System.out.println(">>> SUCCESS! Concurrency test passed without any race conditions! <<<");
                return true;
            } else {
                System.err.println(">>> FAILURE! Race condition detected. Balance mismatch! <<<");
                return false;
            }

        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    public static void main(String[] args) {
        boolean success = runSimulation();
        System.exit(success ? 0 : 1);
    }
}

