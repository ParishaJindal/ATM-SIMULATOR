package com.atm.labs.synchronization;

import java.util.ArrayList;
import java.util.List;

/**
 * LAB 13-15: Race Condition and Synchronization.
 * Compares an unsynchronized shared BankAccount/Counter against a synchronized-method version
 * across multiple concurrent threads, explaining lost updates.
 */
public class RaceConditionDemo {

    /**
     * Unsynchronized account: compound read-modify-write (balance = balance + amount)
     * is NOT atomic, so interleaved threads overwrite each other's updates.
     */
    public static class UnsafeBankAccount {
        private int balance = 0;

        public void deposit(int amount) {
            int current = this.balance;
            // Yield/pause slightly between read and write to make interleaving clearly observable
            Thread.yield();
            this.balance = current + amount;
        }

        public int getBalance() {
            return balance;
        }
    }

    /**
     * Synchronized account: synchronized keyword enforces mutual exclusion via intrinsic monitor lock,
     * guaranteeing only one thread reads and updates balance at a time.
     */
    public static class SynchronizedBankAccount {
        private int balance = 0;

        public synchronized void deposit(int amount) {
            int current = this.balance;
            Thread.yield();
            this.balance = current + amount;
        }

        public synchronized int getBalance() {
            return balance;
        }
    }

    public static int runUnsafeSimulation(int threads, int incrementsPerThread) throws InterruptedException {
        UnsafeBankAccount unsafeAccount = new UnsafeBankAccount();
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                for (int j = 0; j < incrementsPerThread; j++) {
                    unsafeAccount.deposit(1);
                }
            });
            workers.add(t);
            t.start();
        }
        for (Thread t : workers) {
            t.join();
        }
        return unsafeAccount.getBalance();
    }

    public static int runSynchronizedSimulation(int threads, int incrementsPerThread) throws InterruptedException {
        SynchronizedBankAccount safeAccount = new SynchronizedBankAccount();
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                for (int j = 0; j < incrementsPerThread; j++) {
                    safeAccount.deposit(1);
                }
            });
            workers.add(t);
            t.start();
        }
        for (Thread t : workers) {
            t.join();
        }
        return safeAccount.getBalance();
    }

    public static void main(String[] args) throws InterruptedException {
        int threads = 8;
        int incrementsPerThread = 2000;
        int expected = threads * incrementsPerThread;

        int unsafeResult = runUnsafeSimulation(threads, incrementsPerThread);
        int safeResult = runSynchronizedSimulation(threads, incrementsPerThread);

        System.out.println("Expected Final Balance      : " + expected);
        System.out.println("Unsynchronized Result       : " + unsafeResult + " (lost updates: " + (expected - unsafeResult) + ")");
        System.out.println("Synchronized Method Result  : " + safeResult + " (exact match: " + (safeResult == expected) + ")");
        System.out.println("Why they differ: 'balance = current + amount' performs READ -> ADD -> WRITE in 3 steps.");
        System.out.println("Without synchronization, two threads can read the same value and overwrite one update.");
    }
}
